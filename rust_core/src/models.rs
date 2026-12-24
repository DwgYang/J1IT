use thiserror::Error;

/// Category of a saved place for the lucky wheel.
#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Enum)]
pub enum PlaceCategory {
    Food,
    Hangout,
}

impl PlaceCategory {
    pub fn as_str(self) -> &'static str {
        match self {
            Self::Food => "food",
            Self::Hangout => "hangout",
        }
    }

    pub fn from_db(value: &str) -> Result<Self, J1itError> {
        match value {
            "food" => Ok(Self::Food),
            "hangout" => Ok(Self::Hangout),
            other => Err(J1itError::InvalidData {
                detail: format!("Unknown place category: {other}"),
            }),
        }
    }
}

/// Offline-first cloud synchronization state for a record.
#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Enum)]
pub enum SyncStatus {
    Pending,
    Synced,
    DeletedPending,
}

impl SyncStatus {
    pub fn as_str(self) -> &'static str {
        match self {
            Self::Pending => "pending",
            Self::Synced => "synced",
            Self::DeletedPending => "deleted_pending",
        }
    }

    pub fn from_db(value: &str) -> Result<Self, J1itError> {
        match value {
            "pending" => Ok(Self::Pending),
            "synced" => Ok(Self::Synced),
            "deleted_pending" => Ok(Self::DeletedPending),
            other => Err(J1itError::InvalidData {
                detail: format!("Unknown sync status: {other}"),
            }),
        }
    }
}

/// A saved food or hangout location stored locally and synced to the cloud.
#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct Place {
    pub id: String,
    pub name: String,
    pub address: String,
    pub latitude: f64,
    pub longitude: f64,
    pub category: PlaceCategory,
    pub image_path: Option<String>,
    pub tiktok_url: Option<String>,
    pub facebook_url: Option<String>,
    pub notes: Option<String>,
    pub sync_status: SyncStatus,
    pub created_at: i64,
    pub updated_at: i64,
}

/// Input payload used when adding a new place from the UI or TikTok extractor.
#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct NewPlace {
    pub name: String,
    pub address: String,
    pub latitude: f64,
    pub longitude: f64,
    pub category: PlaceCategory,
    pub image_path: Option<String>,
    pub tiktok_url: Option<String>,
    pub facebook_url: Option<String>,
    pub notes: Option<String>,
}

/// A place paired with its distance in kilometers from the user's current GPS position.
#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct WheelCandidate {
    pub place: Place,
    pub distance_km: f64,
}

/// Errors exposed across the UniFFI boundary to Kotlin.
#[derive(Debug, Error, uniffi::Error)]
pub enum J1itError {
    #[error("Database error: {detail}")]
    Database { detail: String },
    #[error("Invalid input: {detail}")]
    InvalidData { detail: String },
}

impl From<rusqlite::Error> for J1itError {
    fn from(err: rusqlite::Error) -> Self {
        Self::Database {
            detail: err.to_string(),
        }
    }
}
