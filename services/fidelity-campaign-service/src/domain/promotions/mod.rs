//! Promotion domain rules for campaigns, eligibility evaluation, and reward catalog.

// src/domain/promotions/mod.rs
use crate::domain::shared::tier::Tier;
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
    pub id: uuid::Uuid,
    pub name: String,
    pub kind: OfferKind, // maps to offre.type
    pub points_cost: i64,
    pub value_tnd: Option<f64>, // offre.valeur_remise
    pub min_tier: Option<Tier>,
    pub quota_max: Option<i32>,
    pub quota_used: i32,
    pub is_active: bool, // statut == 'ACTIVE' + within date window
}

#[derive(Debug, Clone, Copy)]
pub enum OfferKind {
    Percentage,
    Amount,
    Maintenance,
    Event,
    TestDrive,
    Other,
}

impl OfferKind {
    /// Converts the persisted offer type into its domain representation.
    pub fn from_db(value: &str) -> Self {
        match value {
            "REMISE_POURCENTAGE" => Self::Percentage,
            "REMISE_MONTANT" => Self::Amount,
            "AVANTAGE_ENTRETIEN" => Self::Maintenance,
            "INVITATION_EVENEMENT" => Self::Event,
            "OFFRE_ESSAI" => Self::TestDrive,
            _ => Self::Other,
        }
    }
}

impl Offer {
    pub fn quota_exhausted(&self) -> bool {
        matches!(self.quota_max, Some(max) if self.quota_used >= max)
    }
    /// Falls back to 1 pt = 0.02 TND when the offer has no explicit discount value.
    pub fn effective_value_tnd(&self) -> f64 {
        self.value_tnd
            .unwrap_or_else(|| self.points_cost as f64 * 0.02)
    }
}
