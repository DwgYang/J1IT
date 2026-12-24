use std::collections::HashMap;
use std::path::PathBuf;
use std::sync::Arc;

use axum::http::{HeaderMap, StatusCode};
use reqwest::Client;
use serde::{Deserialize, Serialize};
use tokio::sync::Mutex;

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
pub struct CloudPlace {
    pub id: String,
    pub name: String,
    pub address: String,
    pub latitude: f64,
    pub longitude: f64,
    pub category: String,
    pub tiktok_url: Option<String>,
    pub facebook_url: Option<String>,
    pub notes: Option<String>,
    pub sync_status: String,
    pub created_at: i64,
    pub updated_at: i64,
}

#[derive(Debug, Deserialize)]
pub struct SyncRequest {
    pub places: Vec<CloudPlace>,
}

#[derive(Debug, Serialize)]
pub struct SyncResponse {
    pub user_id: String,
    pub synced_ids: Vec<String>,
    pub remote_places: Vec<CloudPlace>,
}

#[derive(Debug, Deserialize)]
struct GoogleTokenInfo {
    sub: String,
}

#[derive(Clone)]
pub struct CloudStore {
    path: PathBuf,
    data: Arc<Mutex<HashMap<String, Vec<CloudPlace>>>>,
}

impl CloudStore {
    pub fn load(path: PathBuf) -> Self {
        let initial = std::fs::read_to_string(&path)
            .ok()
            .and_then(|s| serde_json::from_str::<HashMap<String, Vec<CloudPlace>>>(&s).ok())
            .unwrap_or_default();

        Self {
            path,
            data: Arc::new(Mutex::new(initial)),
        }
    }

    pub async fn merge_and_list(
        &self,
        user_id: &str,
        incoming: Vec<CloudPlace>,
    ) -> Result<(Vec<String>, Vec<CloudPlace>), String> {
        let mut guard = self.data.lock().await;
        let user_places = guard.entry(user_id.to_string()).or_default();
        let mut synced_ids = Vec::with_capacity(incoming.len());

        for item in incoming {
            synced_ids.push(item.id.clone());
            if item.sync_status == "deleted_pending" {
                user_places.retain(|p| p.id != item.id);
                continue;
            }

            let mut normalized = item;
            normalized.sync_status = "synced".to_string();

            if let Some(existing) = user_places.iter_mut().find(|p| p.id == normalized.id) {
                if normalized.updated_at >= existing.updated_at {
                    *existing = normalized;
                }
            } else {
                user_places.push(normalized);
            }
        }

        let snapshot = user_places.clone();
        let json = serde_json::to_string_pretty(&*guard)
            .map_err(|e| format!("Failed to serialize cloud store: {e}"))?;
        std::fs::write(&self.path, json)
            .map_err(|e| format!("Failed to write cloud store: {e}"))?;

        Ok((synced_ids, snapshot))
    }
}

/// Resolves the authenticated Google `sub` from `Authorization: Bearer <id_token>`,
/// or falls back to `X-Dev-User` for local emulator testing when `REQUIRE_GOOGLE_AUTH` is unset.
pub async fn resolve_user_id(
    client: &Client,
    headers: &HeaderMap,
) -> Result<String, (StatusCode, String)> {
    if let Some(auth_val) = headers
        .get(axum::http::header::AUTHORIZATION)
        .and_then(|v| v.to_str().ok())
    {
        if let Some(token) = auth_val.strip_prefix("Bearer ").map(str::trim) {
            if !token.is_empty() {
                let resp = client
                    .get("https://oauth2.googleapis.com/tokeninfo")
                    .query(&[("id_token", token)])
                    .send()
                    .await
                    .map_err(|e| (StatusCode::BAD_GATEWAY, format!("Google verify failed: {e}")))?;

                if !resp.status().is_success() {
                    return Err((StatusCode::UNAUTHORIZED, "Invalid Google ID token".to_string()));
                }

                let info: GoogleTokenInfo = resp
                    .json()
                    .await
                    .map_err(|e| (StatusCode::BAD_GATEWAY, format!("Invalid tokeninfo JSON: {e}")))?;
                return Ok(format!("google:{}", info.sub));
            }
        }
    }

    let require_auth = std::env::var("REQUIRE_GOOGLE_AUTH").as_deref() == Ok("true");
    if !require_auth {
        if let Some(dev_user) = headers
            .get("X-Dev-User")
            .and_then(|v| v.to_str().ok())
            .map(str::trim)
            .filter(|s| !s.is_empty())
        {
            return Ok(format!("dev:{dev_user}"));
        }
    }

    Err((StatusCode::UNAUTHORIZED, "Missing Google Authorization token".to_string()))
}
