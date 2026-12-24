use reqwest::Client;
use serde::Deserialize;

const MAX_INLINE_VIDEO_BYTES: usize = 12 * 1024 * 1024;
const BROWSER_UA: &str = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36";

#[derive(Debug, Clone)]
pub struct TikTokMetadata {
    pub resolved_url: String,
    pub title: String,
    pub author_name: Option<String>,
    pub poi_name: Option<String>,
    pub video_mp4: Option<Vec<u8>>,
    pub images: Vec<(String, Vec<u8>)>,
}

#[derive(Debug, Deserialize)]
struct OEmbedResponse {
    title: Option<String>,
    author_name: Option<String>,
    thumbnail_url: Option<String>,
}

#[derive(Debug, Deserialize)]
struct TikWmResponse {
    code: Option<i32>,
    data: Option<TikWmData>,
}

#[derive(Debug, Deserialize)]
struct TikWmData {
    title: Option<String>,
    play: Option<String>,
    cover: Option<String>,
    origin_cover: Option<String>,
    author: Option<TikWmAuthor>,
    poi_info: Option<TikWmPoi>,
}

#[derive(Debug, Deserialize)]
struct TikWmAuthor {
    nickname: Option<String>,
}

#[derive(Debug, Deserialize)]
struct TikWmPoi {
    name: Option<String>,
    address: Option<String>,
}

/// Resolves shortened TikTok links, fetches video MP4 + cover frames + POI + caption.
pub async fn fetch_tiktok_metadata(client: &Client, raw_url: &str) -> Result<TikTokMetadata, String> {
    let trimmed = raw_url.trim();
    if trimmed.is_empty() {
        return Err("URL cannot be empty".to_string());
    }

    let resolved_url = match client
        .get(trimmed)
        .header("User-Agent", BROWSER_UA)
        .send()
        .await
    {
        Ok(resp) => resp.url().to_string(),
        Err(_) => trimmed.to_string(),
    };

    // 1. Try TikWM public endpoint to obtain the actual MP4 video + POI + covers.
    if let Some(meta) = try_fetch_via_tikwm(client, &resolved_url).await {
        return Ok(meta);
    }

    // 2. Fallback to TikTok official oEmbed (caption + cover thumbnail).
    let oembed_resp = client
        .get("https://www.tiktok.com/oembed")
        .query(&[("url", resolved_url.as_str())])
        .header("User-Agent", BROWSER_UA)
        .send()
        .await
        .map_err(|e| format!("Failed to reach TikTok oEmbed: {e}"))?;

    if !oembed_resp.status().is_success() {
        return Err(format!(
            "TikTok oEmbed returned status {}",
            oembed_resp.status()
        ));
    }

    let oembed: OEmbedResponse = oembed_resp
        .json()
        .await
        .map_err(|e| format!("Invalid TikTok oEmbed JSON: {e}"))?;

    let mut images = Vec::new();
    if let Some(thumb_url) = oembed.thumbnail_url.filter(|u| !u.is_empty()) {
        if let Some(img) = fetch_binary_with_mime(client, &thumb_url, "image/jpeg", 4 * 1024 * 1024).await {
            images.push(img);
        }
    }

    Ok(TikTokMetadata {
        resolved_url,
        title: oembed.title.unwrap_or_default(),
        author_name: oembed.author_name,
        poi_name: None,
        video_mp4: None,
        images,
    })
}

async fn try_fetch_via_tikwm(client: &Client, url: &str) -> Option<TikTokMetadata> {
    let resp = client
        .get("https://www.tikwm.com/api/")
        .query(&[("url", url)])
        .header("User-Agent", BROWSER_UA)
        .send()
        .await
        .ok()?;

    if !resp.status().is_success() {
        return None;
    }

    let parsed: TikWmResponse = resp.json().await.ok()?;
    if parsed.code != Some(0) {
        return None;
    }
    let data = parsed.data?;

    let poi_name = data.poi_info.and_then(|poi| {
        match (poi.name.filter(|s| !s.is_empty()), poi.address.filter(|s| !s.is_empty())) {
            (Some(n), Some(a)) => Some(format!("{n} ({a})")),
            (Some(n), None) => Some(n),
            (None, Some(a)) => Some(a),
            (None, None) => None,
        }
    });

    // Download actual video MP4 (within Gemini inlineData limit) so AI can read text across all frames.
    let video_mp4 = match data.play.filter(|u| !u.is_empty()) {
        Some(play_url) => fetch_binary_with_mime(client, &play_url, "video/mp4", MAX_INLINE_VIDEO_BYTES)
            .await
            .map(|(_, bytes)| bytes),
        None => None,
    };

    // Always grab cover images as backup / extra visual context if video download was skipped/too large.
    let mut images = Vec::new();
    if video_mp4.is_none() {
        for cover_url in [data.origin_cover, data.cover].into_iter().flatten() {
            if cover_url.is_empty() {
                continue;
            }
            if let Some(img) = fetch_binary_with_mime(client, &cover_url, "image/jpeg", 4 * 1024 * 1024).await {
                images.push(img);
                break;
            }
        }
    }

    Some(TikTokMetadata {
        resolved_url: url.to_string(),
        title: data.title.unwrap_or_default(),
        author_name: data.author.and_then(|a| a.nickname),
        poi_name,
        video_mp4,
        images,
    })
}

async fn fetch_binary_with_mime(
    client: &Client,
    url: &str,
    default_mime: &str,
    max_bytes: usize,
) -> Option<(String, Vec<u8>)> {
    let resp = client
        .get(url)
        .header("User-Agent", BROWSER_UA)
        .send()
        .await
        .ok()?;
    if !resp.status().is_success() {
        return None;
    }
    if let Some(len) = resp.content_length() {
        if len as usize > max_bytes {
            return None;
        }
    }
    let mime = resp
        .headers()
        .get(reqwest::header::CONTENT_TYPE)
        .and_then(|v| v.to_str().ok())
        .unwrap_or(default_mime)
        .split(';')
        .next()
        .unwrap_or(default_mime)
        .to_string();
    let bytes = resp.bytes().await.ok()?.to_vec();
    if bytes.is_empty() || bytes.len() > max_bytes {
        return None;
    }
    Some((mime, bytes))
}
