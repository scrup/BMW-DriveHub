//! Promotion domain rules for campaigns, eligibility evaluation, and reward catalog.

// src/domain/promotions/mod.rs
use chrono::{DateTime, Utc};
use serde::{Deserialize, Serialize};
use uuid::Uuid;

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Campaign {
    pub id: Uuid,
    pub code: String,
    pub name: String,
    pub description: Option<String>,
    pub trigger: String,
    pub start_date: Option<DateTime<Utc>>,
    pub end_date: Option<DateTime<Utc>>,
    pub status: String,
    pub target_segment: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct CampaignInput {
    pub code: String,
    pub name: String,
    pub description: Option<String>,
    pub trigger: String,
    pub start_date: Option<DateTime<Utc>>,
    pub end_date: Option<DateTime<Utc>>,
    pub status: String,
    pub target_segment: Option<String>,
}

#[derive(Debug, Clone)]
pub struct Offer {
    pub id: Uuid,
    pub name: String,
    pub points_cost: i64,
    pub value_tnd: Option<f64>,
    pub is_active: bool,
}

impl Offer {
    /// Falls back to 1 point = 0.02 TND if no discount amount is stored.
    pub fn effective_value_tnd(&self) -> f64 {
        self.value_tnd.unwrap_or_else(|| self.points_cost as f64 * 0.02)
    }
}

#[derive(Debug, Clone, serde::Serialize)]
#[serde(rename_all = "camelCase")]
pub struct ManagedOffer {
    pub id: Uuid,
    pub name: String,
    pub description: Option<String>,
    pub value_tnd: f64,
    pub points_cost: i64,
    pub status: String,
}

#[derive(Debug, Clone, serde::Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct OfferInput {
    pub name: String,
    pub description: Option<String>,
    pub value_tnd: f64,
    pub points_cost: i64,
    pub status: String,
}

#[derive(Debug, Clone, serde::Serialize)]
#[serde(rename_all = "camelCase")]
pub struct LoyaltyTierLevel {
    pub tier: String,
    pub min_points: i64,
    pub multiplier: f64,
    pub order: i32,
}

#[derive(Debug, Clone, serde::Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct LoyaltyTierInput {
    pub tier: String,
    pub min_points: i64,
    pub multiplier: f64,
}
