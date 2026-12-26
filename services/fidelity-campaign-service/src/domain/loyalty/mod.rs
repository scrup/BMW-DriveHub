//! Loyalty domain rules for ledger entries, earning, redemption, expiry, and tiers.

// src/domain/loyalty/mod.rs
pub mod rules;

use chrono::{DateTime, Utc};
use thiserror::Error;

#[derive(Debug, Clone)]
pub struct Account {
    pub id: uuid::Uuid,
    pub balance: i64,      // solde_points — spendable
}

/// What the API returns for a coupon. Pure data, serialises directly.
#[derive(Debug, Clone, serde::Serialize)]
#[serde(rename_all = "camelCase")]
pub struct CouponView {
    pub id: uuid::Uuid,
    pub code: String,
    pub label: String,
    pub category: &'static str,     // "SERVICE" | "ACCESSORY" | "EXPERIENCE"
    pub points_cost: i64,
    pub value_tnd: f64,
    pub status: &'static str,       // "ACTIVE" | "USED" | "EXPIRED"
    pub issued_at: DateTime<Utc>,
    pub expires_at: DateTime<Utc>,
}

#[derive(Debug, Error)]
pub enum RedeemError {
    #[error("Insufficient points: {needed} required, {available} available")]
    InsufficientPoints { needed: i64, available: i64 },
    #[error("Offer is not active")]
    OfferNotActive,
}
