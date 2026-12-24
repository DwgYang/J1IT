use reqwest::Client;
use serde::Deserialize;

#[derive(Debug, Deserialize)]
struct NominatimResult {
    lat: String,
    lon: String,
}

/// Resolves an address string into `(latitude, longitude)` using OpenStreetMap Nominatim.
pub async fn geocode_address(client: &Client, address: &str) -> Option<(f64, f64)> {
    let trimmed = address.trim();
    if trimmed.is_empty() {
        return None;
    }

    let resp = client
        .get("https://nominatim.openstreetmap.org/search")
        .query(&[("format", "json"), ("limit", "1"), ("q", trimmed)])
        .header("User-Agent", "J1IT-App/0.1 (local-dev)")
        .send()
        .await
        .ok()?;

    if !resp.status().is_success() {
        return None;
    }

    let results: Vec<NominatimResult> = resp.json().await.ok()?;
    let first = results.first()?;
    let lat = first.lat.parse::<f64>().ok()?;
    let lon = first.lon.parse::<f64>().ok()?;
    Some((lat, lon))
}
