use std::sync::atomic::{AtomicU64, Ordering};
use std::time::{SystemTime, UNIX_EPOCH};

use rusqlite::{params, Connection, Row};

use crate::models::{J1itError, NewPlace, Place, PlaceCategory, SyncStatus};

static ID_SEQ: AtomicU64 = AtomicU64::new(1);

const SELECT_COLUMNS: &str = "id, name, address, latitude, longitude, category, \
    image_path, tiktok_url, facebook_url, notes, sync_status, created_at, updated_at";

pub fn now_unix_ms() -> i64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_millis() as i64)
        .unwrap_or(0)
}

fn generate_id() -> String {
    let ts = now_unix_ms();
    let seq = ID_SEQ.fetch_add(1, Ordering::Relaxed);
    format!("place_{ts}_{seq}")
}

fn map_place_row(row: &Row<'_>) -> Result<Place, rusqlite::Error> {
    let category_str: String = row.get(5)?;
    let sync_str: String = row.get(10)?;

    let category = PlaceCategory::from_db(&category_str).map_err(|e| {
        rusqlite::Error::FromSqlConversionFailure(5, rusqlite::types::Type::Text, Box::new(e))
    })?;
    let sync_status = SyncStatus::from_db(&sync_str).map_err(|e| {
        rusqlite::Error::FromSqlConversionFailure(10, rusqlite::types::Type::Text, Box::new(e))
    })?;

    Ok(Place {
        id: row.get(0)?,
        name: row.get(1)?,
        address: row.get(2)?,
        latitude: row.get(3)?,
        longitude: row.get(4)?,
        category,
        image_path: row.get(6)?,
        tiktok_url: row.get(7)?,
        facebook_url: row.get(8)?,
        notes: row.get(9)?,
        sync_status,
        created_at: row.get(11)?,
        updated_at: row.get(12)?,
    })
}

/// Initializes the SQLite schema for offline-first place storage.
pub fn init_schema(conn: &Connection) -> Result<(), J1itError> {
    conn.execute_batch(
        "
        PRAGMA journal_mode = WAL;
        CREATE TABLE IF NOT EXISTS places (
            id TEXT PRIMARY KEY,
            name TEXT NOT NULL,
            address TEXT NOT NULL,
            latitude REAL NOT NULL,
            longitude REAL NOT NULL,
            category TEXT NOT NULL,
            image_path TEXT,
            tiktok_url TEXT,
            facebook_url TEXT,
            notes TEXT,
            sync_status TEXT NOT NULL DEFAULT 'pending',
            created_at INTEGER NOT NULL,
            updated_at INTEGER NOT NULL
        );
        CREATE INDEX IF NOT EXISTS idx_places_category ON places(category);
        CREATE INDEX IF NOT EXISTS idx_places_sync ON places(sync_status);
        ",
    )?;
    Ok(())
}

/// Inserts a new place marked as `pending` for cloud sync.
pub fn insert_place(conn: &Connection, input: NewPlace) -> Result<Place, J1itError> {
    let name = input.name.trim().to_string();
    let address = input.address.trim().to_string();
    if name.is_empty() || address.is_empty() {
        return Err(J1itError::InvalidData {
            detail: "Name and address cannot be empty".to_string(),
        });
    }

    let now = now_unix_ms();
    let place = Place {
        id: generate_id(),
        name,
        address,
        latitude: input.latitude,
        longitude: input.longitude,
        category: input.category,
        image_path: input.image_path,
        tiktok_url: input.tiktok_url,
        facebook_url: input.facebook_url,
        notes: input.notes,
        sync_status: SyncStatus::Pending,
        created_at: now,
        updated_at: now,
    };

    conn.execute(
        "INSERT INTO places (
            id, name, address, latitude, longitude, category,
            image_path, tiktok_url, facebook_url, notes,
            sync_status, created_at, updated_at
        ) VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11, ?12, ?13)",
        params![
            place.id,
            place.name,
            place.address,
            place.latitude,
            place.longitude,
            place.category.as_str(),
            place.image_path,
            place.tiktok_url,
            place.facebook_url,
            place.notes,
            place.sync_status.as_str(),
            place.created_at,
            place.updated_at,
        ],
    )?;

    Ok(place)
}

/// Lists active (non-deleted) places, optionally filtered by category.
pub fn list_active_places(
    conn: &Connection,
    category: Option<PlaceCategory>,
) -> Result<Vec<Place>, J1itError> {
    let sql = match category {
        Some(_) => format!(
            "SELECT {SELECT_COLUMNS} FROM places \
             WHERE sync_status != 'deleted_pending' AND category = ?1 \
             ORDER BY created_at DESC"
        ),
        None => format!(
            "SELECT {SELECT_COLUMNS} FROM places \
             WHERE sync_status != 'deleted_pending' \
             ORDER BY created_at DESC"
        ),
    };

    let mut stmt = conn.prepare(&sql)?;
    let rows = match category {
        Some(cat) => stmt.query_map(params![cat.as_str()], map_place_row)?,
        None => stmt.query_map([], map_place_row)?,
    };

    rows.collect::<Result<Vec<_>, _>>().map_err(Into::into)
}

/// Soft-deletes synced places for cloud propagation, or deletes unsynced ones immediately.
pub fn delete_place(conn: &Connection, id: &str) -> Result<(), J1itError> {
    let status: Option<String> = conn
        .query_row(
            "SELECT sync_status FROM places WHERE id = ?1",
            params![id],
            |row| row.get(0),
        )
        .ok();

    match status.as_deref() {
        Some("pending") => {
            conn.execute("DELETE FROM places WHERE id = ?1", params![id])?;
        }
        Some(_) => {
            conn.execute(
                "UPDATE places SET sync_status = 'deleted_pending', updated_at = ?2 WHERE id = ?1",
                params![id, now_unix_ms()],
            )?;
        }
        None => {}
    }
    Ok(())
}

/// Returns records waiting to be uploaded or deleted on the cloud.
pub fn list_pending_sync(conn: &Connection) -> Result<Vec<Place>, J1itError> {
    let sql = format!(
        "SELECT {SELECT_COLUMNS} FROM places WHERE sync_status != 'synced' ORDER BY updated_at ASC"
    );
    let mut stmt = conn.prepare(&sql)?;
    let rows = stmt.query_map([], map_place_row)?;
    rows.collect::<Result<Vec<_>, _>>().map_err(Into::into)
}

/// Marks uploaded places as synced and removes rows that were pending deletion.
pub fn mark_synced(conn: &mut Connection, ids: &[String]) -> Result<(), J1itError> {
    let tx = conn.transaction()?;
    for id in ids {
        let deleted = tx.execute(
            "DELETE FROM places WHERE id = ?1 AND sync_status = 'deleted_pending'",
            params![id],
        )?;
        if deleted == 0 {
            tx.execute(
                "UPDATE places SET sync_status = 'synced' WHERE id = ?1",
                params![id],
            )?;
        }
    }
    tx.commit()?;
    Ok(())
}

/// Counts all non-deleted places in the local store.
pub fn count_active_places(conn: &Connection) -> Result<i64, J1itError> {
    let count: i64 = conn.query_row(
        "SELECT COUNT(*) FROM places WHERE sync_status != 'deleted_pending'",
        [],
        |row| row.get(0),
    )?;
    Ok(count)
}

/// Removes only untouched default sample rows so they can be re-centered around real GPS.
pub fn delete_default_samples(conn: &Connection) -> Result<(), J1itError> {
    conn.execute(
        "DELETE FROM places WHERE notes = 'Mẫu gợi ý mặc định'",
        [],
    )?;
    Ok(())
}

/// Replaces all local places with freshly imported rows from a Google Sheet.
pub fn replace_all_places(conn: &mut Connection, items: &[NewPlace]) -> Result<u32, J1itError> {
    let tx = conn.transaction()?;
    tx.execute("DELETE FROM places", [])?;

    let mut inserted = 0u32;
    for input in items {
        let name = input.name.trim().to_string();
        let address = input.address.trim().to_string();
        if name.is_empty() || address.is_empty() {
            continue;
        }
        let now = now_unix_ms();
        let id = generate_id();
        tx.execute(
            "INSERT INTO places (
                id, name, address, latitude, longitude, category,
                image_path, tiktok_url, facebook_url, notes,
                sync_status, created_at, updated_at
            ) VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, 'pending', ?11, ?12)",
            params![
                id,
                name,
                address,
                input.latitude,
                input.longitude,
                input.category.as_str(),
                input.image_path,
                input.tiktok_url,
                input.facebook_url,
                input.notes,
                now,
                now,
            ],
        )?;
        inserted += 1;
    }

    tx.commit()?;
    Ok(inserted)
}

/// Updates coordinates for a place after background geocoding resolves its street address.
pub fn update_place_coords(
    conn: &Connection,
    id: &str,
    latitude: f64,
    longitude: f64,
) -> Result<(), J1itError> {
    conn.execute(
        "UPDATE places SET latitude = ?2, longitude = ?3, updated_at = ?4 WHERE id = ?1",
        params![id, latitude, longitude, now_unix_ms()],
    )?;
    Ok(())
}

/// Marks or unmarks a place as visited in its notes so the "Chưa đi" filter stays accurate.
pub fn set_place_visited(conn: &Connection, id: &str, visited: bool) -> Result<(), J1itError> {
    let existing: Option<String> = conn
        .query_row("SELECT notes FROM places WHERE id = ?1", params![id], |row| {
            row.get(0)
        })
        .ok()
        .flatten();

    let base = existing
        .unwrap_or_default()
        .replace("Vẫn chưa đi • ", "")
        .replace(" • Vẫn chưa đi", "")
        .replace("Vẫn chưa đi", "")
        .replace("Đã đến • ", "")
        .replace(" • Đã đến", "")
        .replace("Đã đến", "")
        .trim()
        .to_string();

    let updated_notes: Option<String> = if visited {
        Some(if base.is_empty() {
            "Đã đến".to_string()
        } else {
            format!("{base} • Đã đến")
        })
    } else if base.is_empty() {
        None
    } else {
        Some(base)
    };

    conn.execute(
        "UPDATE places SET notes = ?2, sync_status = 'pending', updated_at = ?3 WHERE id = ?1",
        params![id, updated_notes, now_unix_ms()],
    )?;
    Ok(())
}

/// Saves a 1-5 star rating and short comment while marking the place as visited.
pub fn rate_visited_place(
    conn: &Connection,
    id: &str,
    rating: u8,
    comment: &str,
) -> Result<(), J1itError> {
    let existing: Option<String> = conn
        .query_row("SELECT notes FROM places WHERE id = ?1", params![id], |row| {
            row.get(0)
        })
        .ok()
        .flatten();

    let mut parts: Vec<String> = existing
        .unwrap_or_default()
        .split(" • ")
        .map(str::trim)
        .filter(|s| {
            !s.is_empty()
                && *s != "Vẫn chưa đi"
                && !s.eq_ignore_ascii_case("Đã đến")
                && !s.starts_with("Đánh giá:")
        })
        .map(str::to_string)
        .collect();

    if (1..=5).contains(&rating) {
        parts.push(format!("Đánh giá: {rating}/5★"));
    }
    parts.push("Đã đến".to_string());
    let trimmed_comment = comment.trim();
    if !trimmed_comment.is_empty() {
        parts.push(trimmed_comment.to_string());
    }

    let updated = parts.join(" • ");
    conn.execute(
        "UPDATE places SET notes = ?2, sync_status = 'pending', updated_at = ?3 WHERE id = ?1",
        params![id, updated, now_unix_ms()],
    )?;
    Ok(())
}

/// Merges cloud-synced places into local SQLite without overwriting pending local edits.
pub fn upsert_synced_places(conn: &mut Connection, places: &[Place]) -> Result<u32, J1itError> {
    let tx = conn.transaction()?;
    let mut merged = 0u32;

    for place in places {
        let local_status: Option<String> = tx
            .query_row(
                "SELECT sync_status FROM places WHERE id = ?1",
                params![place.id],
                |row| row.get(0),
            )
            .ok();

        if matches!(local_status.as_deref(), Some("pending") | Some("deleted_pending")) {
            continue;
        }

        tx.execute(
            "INSERT INTO places (
                id, name, address, latitude, longitude, category,
                image_path, tiktok_url, facebook_url, notes,
                sync_status, created_at, updated_at
            ) VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, 'synced', ?11, ?12)
            ON CONFLICT(id) DO UPDATE SET
                name = excluded.name,
                address = excluded.address,
                latitude = excluded.latitude,
                longitude = excluded.longitude,
                category = excluded.category,
                tiktok_url = excluded.tiktok_url,
                facebook_url = excluded.facebook_url,
                notes = excluded.notes,
                sync_status = 'synced',
                updated_at = excluded.updated_at
            WHERE excluded.updated_at >= places.updated_at",
            params![
                place.id,
                place.name,
                place.address,
                place.latitude,
                place.longitude,
                place.category.as_str(),
                place.image_path,
                place.tiktok_url,
                place.facebook_url,
                place.notes,
                place.created_at,
                place.updated_at,
            ],
        )?;
        merged += 1;
    }

    tx.commit()?;
    Ok(merged)
}
