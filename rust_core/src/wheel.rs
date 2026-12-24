use std::collections::HashSet;
use std::time::{SystemTime, UNIX_EPOCH};

use crate::geo::haversine_km;
use crate::models::{Place, WheelCandidate};

/// Filters places by optional radius and excluded IDs, then sorts nearest first.
pub fn build_candidates(
    places: Vec<Place>,
    user_lat: f64,
    user_lng: f64,
    max_radius_km: f64,
    excluded_ids: &[String],
) -> Vec<WheelCandidate> {
    let excluded: HashSet<&str> = excluded_ids.iter().map(String::as_str).collect();
    let enforce_radius = max_radius_km > 0.0;

    let mut candidates: Vec<WheelCandidate> = places
        .into_iter()
        .filter(|place| !excluded.contains(place.id.as_str()))
        .filter_map(|place| {
            let has_coords = place.latitude.abs() > 0.0001 || place.longitude.abs() > 0.0001;
            if !has_coords {
                // Keep un-geocoded places available with -1.0 sentinel distance.
                return Some(WheelCandidate {
                    place,
                    distance_km: -1.0,
                });
            }
            let distance_km = haversine_km(user_lat, user_lng, place.latitude, place.longitude);
            if enforce_radius && distance_km > max_radius_km {
                return None;
            }
            Some(WheelCandidate { place, distance_km })
        })
        .collect();

    candidates.sort_by(|a, b| match (a.distance_km < 0.0, b.distance_km < 0.0) {
        (false, true) => std::cmp::Ordering::Less,
        (true, false) => std::cmp::Ordering::Greater,
        _ => a.distance_km.total_cmp(&b.distance_km),
    });
    candidates
}

/// Picks a pseudo-random index in `[0, len)` without requiring external RNG crates.
pub fn pick_random_index(len: usize) -> Option<usize> {
    if len == 0 {
        return None;
    }
    let nanos = SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_nanos() as u64)
        .unwrap_or(0x9E37_79B9_7F4A_7C15);

    // SplitMix64 mixing step for well-distributed lower bits.
    let mut z = nanos.wrapping_add(0x9E37_79B9_7F4A_7C15);
    z = (z ^ (z >> 30)).wrapping_mul(0xBF58_476D_1CE4_E5B9);
    z = (z ^ (z >> 27)).wrapping_mul(0x94D0_49BB_1331_11EB);
    z ^= z >> 31;

    Some((z as usize) % len)
}

/// Selects one candidate using Smart Spin weights: unvisited places are 3x more likely
/// than places already marked `"Đã đến"`, reducing repeats while keeping all options alive.
pub fn spin_candidates(candidates: &[WheelCandidate]) -> Option<WheelCandidate> {
    if candidates.is_empty() {
        return None;
    }
    let weights: Vec<usize> = candidates
        .iter()
        .map(|c| {
            let visited = c
                .place
                .notes
                .as_deref()
                .map(|n| n.to_lowercase().contains("đã đến"))
                .unwrap_or(false);
            if visited { 1 } else { 3 }
        })
        .collect();
    let total_weight: usize = weights.iter().sum();
    let roll = pick_random_index(total_weight)?;
    let mut acc = 0usize;
    for (idx, w) in weights.iter().enumerate() {
        acc += *w;
        if roll < acc {
            return Some(candidates[idx].clone());
        }
    }
    candidates.last().cloned()
}
