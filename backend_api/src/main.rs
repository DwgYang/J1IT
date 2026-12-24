mod gemini;
mod geocode;
mod models;
mod sync;
mod tiktok;

use std::net::SocketAddr;
use std::path::PathBuf;

use axum::{
    extract::State,
    http::{HeaderMap, StatusCode},
    routing::{get, post},
    Json, Router,
};
use reqwest::Client;

use models::{ExtractTikTokRequest, ExtractTikTokResponse};
use sync::{CloudStore, SyncRequest, SyncResponse};

#[derive(Clone)]
struct AppState {
    client: Client,
    gemini_api_key: Option<String>,
    cloud_store: CloudStore,
}

async fn health() -> &'static str {
    "ok"
}

async fn extract_tiktok(
    State(state): State<AppState>,
    Json(payload): Json<ExtractTikTokRequest>,
) -> Result<Json<ExtractTikTokResponse>, (StatusCode, String)> {
    let meta = tiktok::fetch_tiktok_metadata(&state.client, &payload.url)
        .await
        .map_err(|err| (StatusCode::BAD_GATEWAY, err))?;

    let ai = gemini::extract_place_info(&state.client, &meta, state.gemini_api_key.as_deref())
        .await
        .map_err(|err| (StatusCode::BAD_GATEWAY, err))?;

    let coords = match ai.address.as_deref() {
        Some(addr) => geocode::geocode_address(&state.client, addr).await,
        None => None,
    };

    Ok(Json(ExtractTikTokResponse {
        resolved_url: meta.resolved_url,
        name: ai.name,
        address: ai.address,
        category: ai.category,
        latitude: coords.map(|c| c.0),
        longitude: coords.map(|c| c.1),
        notes: ai.notes,
        confidence: ai.confidence,
        source: ai.source,
    }))
}

async fn sync_places(
    State(state): State<AppState>,
    headers: HeaderMap,
    Json(payload): Json<SyncRequest>,
) -> Result<Json<SyncResponse>, (StatusCode, String)> {
    let user_id = sync::resolve_user_id(&state.client, &headers).await?;
    let (synced_ids, remote_places) = state
        .cloud_store
        .merge_and_list(&user_id, payload.places)
        .await
        .map_err(|err| (StatusCode::INTERNAL_SERVER_ERROR, err))?;

    Ok(Json(SyncResponse {
        user_id,
        synced_ids,
        remote_places,
    }))
}

#[tokio::main]
async fn main() {
    let store_path = std::env::var("CLOUD_STORE_PATH")
        .map(PathBuf::from)
        .unwrap_or_else(|_| PathBuf::from("cloud_store.json"));

    let state = AppState {
        client: Client::new(),
        gemini_api_key: std::env::var("GEMINI_API_KEY").ok(),
        cloud_store: CloudStore::load(store_path),
    };

    let app = Router::new()
        .route("/health", get(health))
        .route("/api/extract-tiktok", post(extract_tiktok))
        .route("/api/sync", post(sync_places))
        .with_state(state);

    let port: u16 = std::env::var("PORT")
        .ok()
        .and_then(|p| p.parse().ok())
        .unwrap_or(8080);
    let addr = SocketAddr::from(([0, 0, 0, 0], port));
    println!("J1IT backend listening on http://{addr}");

    let listener = tokio::net::TcpListener::bind(addr)
        .await
        .expect("failed to bind TCP listener");
    axum::serve(listener, app).await.expect("server error");
}

#[cfg(test)]
mod tests {
    use super::*;
    use models::ExtractedCategory;

    #[test]
    fn parses_gemini_json_with_fences() {
        let raw = "```json\n{\"name\":\"Bún Bò Huế 68\",\"address\":\"68 Lê Văn Sỹ, Q3\",\"category\":\"food\",\"notes\":\"Nước dùng đậm đà\",\"confidence\":\"high\"}\n```";
        let parsed = gemini::parse_gemini_json(raw).unwrap();
        assert_eq!(parsed.name.as_deref(), Some("Bún Bò Huế 68"));
        assert_eq!(parsed.address.as_deref(), Some("68 Lê Văn Sỹ, Q3"));
        assert_eq!(parsed.category, ExtractedCategory::Food);
        assert_eq!(parsed.confidence, "high");
        assert_eq!(parsed.source, "gemini");
    }

    #[test]
    fn heuristic_extracts_hangout_and_separator() {
        let res = gemini::extract_heuristic("Cà Phê Mây - 12 Trần Phú, Đà Lạt #review #checkin", None);
        assert_eq!(res.name.as_deref(), Some("Cà Phê Mây"));
        assert_eq!(res.address.as_deref(), Some("12 Trần Phú, Đà Lạt"));
        assert_eq!(res.category, ExtractedCategory::Hangout);
    }

    #[test]
    fn heuristic_uses_poi_when_caption_lacks_address() {
        let res = gemini::extract_heuristic("Review quán ngon #food", Some("45 Lý Thường Kiệt, Hà Nội"));
        assert_eq!(res.address.as_deref(), Some("45 Lý Thường Kiệt, Hà Nội"));
    }
}
