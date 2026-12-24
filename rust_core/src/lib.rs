mod db;
mod geo;
mod models;
mod sheet;
mod wheel;

use std::sync::Mutex;

use rusqlite::Connection;

pub use models::{J1itError, NewPlace, Place, PlaceCategory, SyncStatus, WheelCandidate};

uniffi::setup_scaffolding!();

/// Main offline-first core engine exposed to Kotlin via UniFFI.
#[derive(uniffi::Object)]
pub struct J1itEngine {
    conn: Mutex<Connection>,
}

#[uniffi::export]
impl J1itEngine {
    /// Opens or creates the SQLite database at `db_path` and runs schema initialization.
    #[uniffi::constructor]
    pub fn new(db_path: String) -> Result<Self, J1itError> {
        let conn = Connection::open(db_path)?;
        db::init_schema(&conn)?;
        Ok(Self {
            conn: Mutex::new(conn),
        })
    }

    /// Saves a new food or hangout spot locally and queues it for cloud backup.
    pub fn add_place(&self, input: NewPlace) -> Result<Place, J1itError> {
        let conn = self.lock_conn()?;
        db::insert_place(&conn, input)
    }

    /// Lists all active places, optionally filtered by `Food` or `Hangout`.
    pub fn list_places(&self, category: Option<PlaceCategory>) -> Result<Vec<Place>, J1itError> {
        let conn = self.lock_conn()?;
        db::list_active_places(&conn, category)
    }

    /// Deletes a place locally (or marks it `DeletedPending` if already synced to cloud).
    pub fn delete_place(&self, id: String) -> Result<(), J1itError> {
        let conn = self.lock_conn()?;
        db::delete_place(&conn, &id)
    }

    /// Returns places within `max_radius_km` (pass `<= 0` for no limit), excluding rejected IDs, sorted nearest first.
    pub fn get_wheel_candidates(
        &self,
        user_lat: f64,
        user_lng: f64,
        max_radius_km: f64,
        category: Option<PlaceCategory>,
        excluded_ids: Vec<String>,
    ) -> Result<Vec<WheelCandidate>, J1itError> {
        let conn = self.lock_conn()?;
        let places = db::list_active_places(&conn, category)?;
        Ok(wheel::build_candidates(
            places,
            user_lat,
            user_lng,
            max_radius_km,
            &excluded_ids,
        ))
    }

    /// Picks one random winner from the current candidate slice list.
    pub fn spin_wheel(&self, candidates: Vec<WheelCandidate>) -> Option<WheelCandidate> {
        wheel::spin_candidates(&candidates)
    }

    /// Lists places created, edited, or deleted offline that still need cloud sync.
    pub fn get_pending_sync_places(&self) -> Result<Vec<Place>, J1itError> {
        let conn = self.lock_conn()?;
        db::list_pending_sync(&conn)
    }

    /// Marks the given IDs as synced (and purges rows waiting for cloud deletion).
    pub fn mark_synced(&self, ids: Vec<String>) -> Result<(), J1itError> {
        let mut conn = self.lock_conn()?;
        db::mark_synced(&mut conn, &ids)
    }

    /// Merges places downloaded from cloud backup into local SQLite.
    pub fn upsert_synced_places(&self, places: Vec<Place>) -> Result<u32, J1itError> {
        let mut conn = self.lock_conn()?;
        db::upsert_synced_places(&mut conn, &places)
    }

    /// Parses a Google Sheet CSV export and loads all places into the lucky wheel.
    pub fn import_sheet_csv(&self, csv_text: String) -> Result<u32, J1itError> {
        let parsed = sheet::parse_sheet_csv(&csv_text);
        if parsed.is_empty() {
            return Err(J1itError::InvalidData {
                detail: "Sheet không có dòng dữ liệu hợp lệ nào".to_string(),
            });
        }
        let mut conn = self.lock_conn()?;
        db::replace_all_places(&mut conn, &parsed)
    }

    /// Updates geocoded coordinates for a place so distance filtering becomes accurate.
    pub fn update_place_coords(
        &self,
        id: String,
        latitude: f64,
        longitude: f64,
    ) -> Result<(), J1itError> {
        let conn = self.lock_conn()?;
        db::update_place_coords(&conn, &id, latitude, longitude)
    }

    /// Marks or unmarks a place as visited locally.
    pub fn set_place_visited(&self, id: String, visited: bool) -> Result<(), J1itError> {
        let conn = self.lock_conn()?;
        db::set_place_visited(&conn, &id, visited)
    }

    /// Saves a 1-5 star rating and short review note while marking the place visited.
    pub fn rate_visited_place(
        &self,
        id: String,
        rating: u8,
        comment: String,
    ) -> Result<(), J1itError> {
        let conn = self.lock_conn()?;
        db::rate_visited_place(&conn, &id, rating, &comment)
    }

    /// Seeds sample nearby places around `(base_lat, base_lng)` only when the database is empty.
    pub fn seed_sample_places_if_empty(
        &self,
        base_lat: f64,
        base_lng: f64,
    ) -> Result<u32, J1itError> {
        let conn = self.lock_conn()?;
        if db::count_active_places(&conn)? > 0 {
            return Ok(0);
        }
        Self::insert_samples(&conn, base_lat, base_lng)
    }

    /// Re-centers untouched default sample places around the user's newly acquired real GPS.
    pub fn recenter_default_samples(&self, base_lat: f64, base_lng: f64) -> Result<u32, J1itError> {
        let conn = self.lock_conn()?;
        let total = db::count_active_places(&conn)?;
        db::delete_default_samples(&conn)?;
        let remaining = db::count_active_places(&conn)?;
        // Only re-seed if all existing rows were default samples (or db was empty).
        if total == 0 || remaining == 0 {
            Self::insert_samples(&conn, base_lat, base_lng)
        } else {
            Ok(0)
        }
    }
}

impl J1itEngine {
    fn insert_samples(conn: &Connection, base_lat: f64, base_lng: f64) -> Result<u32, J1itError> {
        let samples = [
            ("Phở Bò Góc Phố", "12 Nguyễn Huệ", 0.003, 0.002, PlaceCategory::Food),
            ("Bún Chả Hà Nội", "45 Lê Lợi", -0.004, 0.003, PlaceCategory::Food),
            ("Cơm Tấm Đêm", "88 Hai Bà Trưng", 0.006, -0.005, PlaceCategory::Food),
            ("Cà Phê Sân Thượng", "21 Trần Hưng Đạo", 0.002, -0.003, PlaceCategory::Hangout),
            ("Công Viên Bờ Sông", "Khu bờ sông trung tâm", -0.005, -0.004, PlaceCategory::Hangout),
        ];

        for (name, address, d_lat, d_lng, category) in samples {
            db::insert_place(
                conn,
                NewPlace {
                    name: name.to_string(),
                    address: address.to_string(),
                    latitude: base_lat + d_lat,
                    longitude: base_lng + d_lng,
                    category,
                    image_path: None,
                    tiktok_url: None,
                    facebook_url: None,
                    notes: Some("Mẫu gợi ý mặc định".to_string()),
                },
            )?;
        }
        Ok(samples.len() as u32)
    }

    fn lock_conn(&self) -> Result<std::sync::MutexGuard<'_, Connection>, J1itError> {
        self.conn.lock().map_err(|_| J1itError::Database {
            detail: "Database mutex poisoned".to_string(),
        })
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn test_engine() -> J1itEngine {
        J1itEngine::new(":memory:".to_string()).expect("in-memory db should open")
    }

    #[test]
    fn filters_by_radius_and_excluded_ids_sorted_nearest() {
        let engine = test_engine();
        let near = engine
            .add_place(NewPlace {
                name: "Bánh Mì Gần".into(),
                address: "10A Đường 1".into(),
                latitude: 10.7769,
                longitude: 106.7009,
                category: PlaceCategory::Food,
                image_path: None,
                tiktok_url: Some("https://vt.tiktok.com/demo1".into()),
                facebook_url: None,
                notes: None,
            })
            .unwrap();

        let mid = engine
            .add_place(NewPlace {
                name: "Trà Sữa Vừa".into(),
                address: "20 Đường 2".into(),
                latitude: 10.7869,
                longitude: 106.7009,
                category: PlaceCategory::Food,
                image_path: None,
                tiktok_url: None,
                facebook_url: None,
                notes: None,
            })
            .unwrap();

        let _far = engine
            .add_place(NewPlace {
                name: "Quán Xa 50km".into(),
                address: "99 Xa Lộ".into(),
                latitude: 11.2000,
                longitude: 106.7009,
                category: PlaceCategory::Food,
                image_path: None,
                tiktok_url: None,
                facebook_url: None,
                notes: None,
            })
            .unwrap();

        let candidates = engine
            .get_wheel_candidates(10.7760, 106.7009, 5.0, Some(PlaceCategory::Food), vec![])
            .unwrap();
        assert_eq!(candidates.len(), 2);
        assert_eq!(candidates[0].place.id, near.id);
        assert_eq!(candidates[1].place.id, mid.id);

        // User presses "No" on `near` -> excluded from next spin.
        let after_no = engine
            .get_wheel_candidates(
                10.7760,
                106.7009,
                5.0,
                Some(PlaceCategory::Food),
                vec![near.id.clone()],
            )
            .unwrap();
        assert_eq!(after_no.len(), 1);
        assert_eq!(after_no[0].place.id, mid.id);

        let picked = engine.spin_wheel(after_no).unwrap();
        assert_eq!(picked.place.id, mid.id);
    }

    #[test]
    fn tracks_offline_sync_and_soft_deletes() {
        let engine = test_engine();
        let p1 = engine
            .add_place(NewPlace {
                name: "Phố Đi Bộ".into(),
                address: "Trung tâm".into(),
                latitude: 10.774,
                longitude: 106.703,
                category: PlaceCategory::Hangout,
                image_path: None,
                tiktok_url: None,
                facebook_url: None,
                notes: None,
            })
            .unwrap();

        assert_eq!(engine.get_pending_sync_places().unwrap().len(), 1);
        engine.mark_synced(vec![p1.id.clone()]).unwrap();
        assert_eq!(engine.get_pending_sync_places().unwrap().len(), 0);

        engine.delete_place(p1.id.clone()).unwrap();
        assert_eq!(engine.list_places(None).unwrap().len(), 0);
        let pending = engine.get_pending_sync_places().unwrap();
        assert_eq!(pending.len(), 1);
        assert_eq!(pending[0].sync_status, SyncStatus::DeletedPending);

        engine.mark_synced(vec![p1.id]).unwrap();
        assert_eq!(engine.get_pending_sync_places().unwrap().len(), 0);
    }

    #[test]
    fn imports_google_sheet_csv_with_quoted_commas_and_newlines() {
        let csv = "Quán Ăn,Món ăn,Địa Chỉ,Link Rview,Đánh Giá,Đã Đi,Chú Thích\n\
Vocuppa Dessert & Cafe,\"Bánh waffle, cà phê\",14 Lý Tự Trọng,Tiktok,0,Vẫn chưa đi,\n\
Ăn vặt Bà Mén,Ăn vặt,\"688 Phương Sài\n\",Tiktok,,,\n\
Ari-kitchen,nhật hàn,48B Đường Lam Sơn,https://vt.tiktok.com/abc,4,Đã đến,\"Ngonnn, đáng quay lại\"";

        let engine = test_engine();
        let count = engine.import_sheet_csv(csv.to_string()).unwrap();
        assert_eq!(count, 3);

        let all = engine.list_places(None).unwrap();
        assert_eq!(all.len(), 3);
        assert!(all.iter().any(|p| p.name == "Ăn vặt Bà Mén" && p.address == "688 Phương Sài"));
        assert!(all
            .iter()
            .any(|p| p.name == "Ari-kitchen" && p.tiktok_url.as_deref() == Some("https://vt.tiktok.com/abc")));
        assert!(all
            .iter()
            .any(|p| p.name == "Vocuppa Dessert & Cafe" && p.category == PlaceCategory::Hangout));
        assert!(all
            .iter()
            .any(|p| p.name == "Ăn vặt Bà Mén" && p.category == PlaceCategory::Food));

        let first_id = all[0].id.clone();
        engine.update_place_coords(first_id.clone(), 12.2388, 109.1967).unwrap();
        let filtered = engine
            .get_wheel_candidates(12.2388, 109.1967, 2.0, None, vec![])
            .unwrap();
        assert!(filtered.iter().any(|c| c.place.id == first_id && c.distance_km >= 0.0));

        engine.set_place_visited(first_id.clone(), true).unwrap();
        let after_visit = engine.list_places(None).unwrap();
        let visited_place = after_visit.iter().find(|p| p.id == first_id).unwrap();
        assert!(visited_place.notes.as_deref().unwrap_or("").contains("Đã đến"));

        engine.set_place_visited(first_id.clone(), false).unwrap();
        let after_unvisit = engine.list_places(None).unwrap();
        let unvisited_place = after_unvisit.iter().find(|p| p.id == first_id).unwrap();
        assert!(!unvisited_place.notes.as_deref().unwrap_or("").contains("Đã đến"));

        engine
            .rate_visited_place(first_id.clone(), 5, "Rất ngon".to_string())
            .unwrap();
        let after_rate = engine.list_places(None).unwrap();
        let rated = after_rate.iter().find(|p| p.id == first_id).unwrap();
        let notes = rated.notes.as_deref().unwrap_or("");
        assert!(notes.contains("5/5★") && notes.contains("Đã đến") && notes.contains("Rất ngon"));
    }
}
