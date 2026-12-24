use serde::{Deserialize, Serialize};

#[derive(Debug, Deserialize)]
pub struct ExtractTikTokRequest {
    pub url: String,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "lowercase")]
pub enum ExtractedCategory {
    Food,
    Hangout,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ExtractTikTokResponse {
    pub resolved_url: String,
    pub name: Option<String>,
    pub address: Option<String>,
    pub category: ExtractedCategory,
    pub latitude: Option<f64>,
    pub longitude: Option<f64>,
    pub notes: Option<String>,
    pub confidence: String,
    pub source: String,
}
