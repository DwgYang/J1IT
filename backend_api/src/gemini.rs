use base64::Engine as _;
use reqwest::Client;
use serde::Deserialize;
use serde_json::json;

use crate::models::ExtractedCategory;
use crate::tiktok::TikTokMetadata;

#[derive(Debug, Clone, Deserialize, PartialEq, Eq)]
pub struct AiExtraction {
    pub name: Option<String>,
    pub address: Option<String>,
    pub category: ExtractedCategory,
    pub notes: Option<String>,
    pub confidence: String,
    pub source: String,
}

#[derive(Debug, Deserialize)]
struct GeminiResponse {
    candidates: Option<Vec<GeminiCandidate>>,
}

#[derive(Debug, Deserialize)]
struct GeminiCandidate {
    content: Option<GeminiContent>,
}

#[derive(Debug, Deserialize)]
struct GeminiContent {
    parts: Option<Vec<GeminiPart>>,
}

#[derive(Debug, Deserialize)]
struct GeminiPart {
    text: Option<String>,
}

#[derive(Debug, Deserialize)]
struct GeminiJsonPayload {
    name: Option<String>,
    address: Option<String>,
    category: Option<String>,
    notes: Option<String>,
    confidence: Option<String>,
}

/// Extracts place name, address, and category by analyzing the full TikTok video (or cover frames)
/// with Gemini Multimodal API when `GEMINI_API_KEY` is set, or falling back to caption/POI heuristics.
pub async fn extract_place_info(
    client: &Client,
    meta: &TikTokMetadata,
    api_key: Option<&str>,
) -> Result<AiExtraction, String> {
    let Some(key) = api_key.filter(|k| !k.trim().is_empty()) else {
        return Ok(extract_heuristic(&meta.title, meta.poi_name.as_deref()));
    };

    let model = std::env::var("GEMINI_MODEL").unwrap_or_else(|_| "gemini-2.5-flash".to_string());
    let endpoint = format!(
        "https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent?key={key}"
    );

    let prompt = format!(
        "Bạn là trợ lý OCR & nhận diện địa điểm ăn uống / đi chơi tại Việt Nam từ video TikTok.\n\
        Caption video: \"{}\"\n\
        Tác giả: \"{}\"\n\
        Thẻ địa điểm (POI) gắn trên TikTok: \"{}\"\n\n\
        NHIỆM VỤ QUAN TRỌNG:\n\
        Hãy xem kỹ TỪNG KHUNG HÌNH TRONG VIDEO (hoặc ảnh đính kèm), đọc toàn bộ chữ chèn trên video, \
        bảng hiệu quán, số nhà, tên đường, địa chỉ cuối video, và lời thoại trong video để trích xuất:\n\
        1. Tên quán / địa điểm (name)\n\
        2. Địa chỉ đầy đủ nhất có thể thấy trong video hoặc caption/POI (address)\n\
        3. Phân loại: \"food\" (ăn uống) hoặc \"hangout\" (cà phê, đi chơi, check-in)\n\
        Trả về DUY NHẤT một JSON hợp lệ (không markdown) theo mẫu:\n\
        {{\"name\": string|null, \"address\": string|null, \"category\": \"food\"|\"hangout\", \"notes\": string|null, \"confidence\": \"high\"|\"medium\"|\"low\"}}\n\
        Nếu thực sự không thấy địa chỉ ở bất kỳ khung hình nào lẫn caption/POI thì để address là null.",
        meta.title,
        meta.author_name.as_deref().unwrap_or(""),
        meta.poi_name.as_deref().unwrap_or("")
    );

    let mut parts = vec![json!({ "text": prompt })];

    let has_video = meta.video_mp4.is_some();
    if let Some(video_bytes) = &meta.video_mp4 {
        let encoded = base64::engine::general_purpose::STANDARD.encode(video_bytes);
        parts.push(json!({
            "inlineData": {
                "mimeType": "video/mp4",
                "data": encoded
            }
        }));
    } else {
        for (mime, bytes) in &meta.images {
            let encoded = base64::engine::general_purpose::STANDARD.encode(bytes);
            parts.push(json!({
                "inlineData": {
                    "mimeType": mime,
                    "data": encoded
                }
            }));
        }
    }

    let body = json!({
        "contents": [{ "parts": parts }],
        "generationConfig": {
            "responseMimeType": "application/json",
            "temperature": 0.1
        }
    });

    let resp = client
        .post(&endpoint)
        .json(&body)
        .send()
        .await
        .map_err(|e| format!("Gemini API request failed: {e}"))?;

    if !resp.status().is_success() {
        let status = resp.status();
        let err_text = resp.text().await.unwrap_or_default();
        return Err(format!("Gemini API error {status}: {err_text}"));
    }

    let parsed: GeminiResponse = resp
        .json()
        .await
        .map_err(|e| format!("Invalid Gemini response JSON: {e}"))?;

    let raw_text = parsed
        .candidates
        .and_then(|mut c| c.pop())
        .and_then(|c| c.content)
        .and_then(|c| c.parts)
        .and_then(|mut p| p.pop())
        .and_then(|p| p.text)
        .ok_or_else(|| "Gemini returned empty text".to_string())?;

    let mut out = parse_gemini_json(&raw_text)?;
    if has_video {
        out.source = "gemini-video".to_string();
    }
    Ok(out)
}

pub fn parse_gemini_json(raw: &str) -> Result<AiExtraction, String> {
    let cleaned = raw
        .trim()
        .trim_start_matches("```json")
        .trim_start_matches("```")
        .trim_end_matches("```")
        .trim();

    let payload: GeminiJsonPayload =
        serde_json::from_str(cleaned).map_err(|e| format!("Failed to parse AI JSON: {e}"))?;

    let category = match payload.category.as_deref() {
        Some("hangout") => ExtractedCategory::Hangout,
        _ => ExtractedCategory::Food,
    };

    Ok(AiExtraction {
        name: payload.name.filter(|s| !s.trim().is_empty()),
        address: payload.address.filter(|s| !s.trim().is_empty()),
        category,
        notes: payload.notes.filter(|s| !s.trim().is_empty()),
        confidence: payload.confidence.unwrap_or_else(|| "medium".to_string()),
        source: "gemini".to_string(),
    })
}

/// Lightweight offline/no-key heuristic fallback when `GEMINI_API_KEY` is not configured.
pub fn extract_heuristic(caption: &str, poi_name: Option<&str>) -> AiExtraction {
    let lower = caption.to_lowercase();
    let category = if lower.contains("cafe")
        || lower.contains("cà phê")
        || lower.contains("check in")
        || lower.contains("công viên")
        || lower.contains("đi chơi")
    {
        ExtractedCategory::Hangout
    } else {
        ExtractedCategory::Food
    };

    let without_tags: String = caption
        .split_whitespace()
        .filter(|w| !w.starts_with('#'))
        .collect::<Vec<_>>()
        .join(" ");

    let (name, mut address) = if let Some((left, right)) = without_tags.split_once(" - ") {
        (
            Some(left.trim().to_string()).filter(|s| !s.is_empty()),
            Some(right.trim().to_string()).filter(|s| !s.is_empty()),
        )
    } else {
        (
            Some(without_tags.chars().take(60).collect::<String>())
                .map(|s| s.trim().to_string())
                .filter(|s| !s.is_empty()),
            None,
        )
    };

    if address.is_none() {
        address = poi_name.map(str::trim).filter(|s| !s.is_empty()).map(str::to_string);
    }

    AiExtraction {
        name,
        address,
        category,
        notes: Some(caption.to_string()).filter(|s| !s.trim().is_empty()),
        confidence: "low".to_string(),
        source: "heuristic".to_string(),
    }
}
