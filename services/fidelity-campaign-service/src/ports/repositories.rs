//! Repository port declarations belong here, keeping application logic independent of SQLx.

// src/ports/repositories.rs
use async_trait::async_trait;
use chrono::{DateTime, Utc};
use uuid::Uuid;

use crate::domain::loyalty::{CouponView, RedeemError};
use crate::domain::notifications::Notification;
use crate::domain::promotions::{
    Campaign, CampaignInput, LoyaltyTierInput, LoyaltyTierLevel, ManagedOffer, OfferInput,
};

#[async_trait]
pub trait CampaignRepository: Send + Sync {
    async fn list(&self) -> Result<Vec<Campaign>, anyhow::Error>;
    async fn create(&self, input: CampaignInput) -> Result<Campaign, anyhow::Error>;
    async fn update(
        &self,
        id: Uuid,
        input: CampaignInput,
    ) -> Result<Option<Campaign>, anyhow::Error>;
    async fn delete(&self, id: Uuid) -> Result<bool, anyhow::Error>;
}

#[async_trait]
pub trait LoyaltyManagementRepository: Send + Sync {
    async fn list_offers(&self, include_inactive: bool) -> Result<Vec<ManagedOffer>, anyhow::Error>;
    async fn create_offer(&self, input: OfferInput) -> Result<ManagedOffer, anyhow::Error>;
    async fn update_offer(&self, id: Uuid, input: OfferInput) -> Result<Option<ManagedOffer>, anyhow::Error>;
    async fn delete_offer(&self, id: Uuid) -> Result<bool, anyhow::Error>;
    async fn list_tiers(&self) -> Result<Vec<LoyaltyTierLevel>, anyhow::Error>;
    async fn update_tiers(&self, tiers: Vec<LoyaltyTierInput>) -> Result<Vec<LoyaltyTierLevel>, anyhow::Error>;
}

#[async_trait]
pub trait CouponRepository: Send + Sync {
    /// Create a bronze loyalty account for this identity if one does not exist.
    /// The client ID comes from the authenticated Keycloak subject.
    async fn ensure_account(
        &self,
        client_id: Uuid,
    ) -> Result<(AccountProfile, bool), anyhow::Error>;
    /// Delete the loyalty account and its owned ledger/coupon records atomically.
    async fn delete_account(&self, client_id: Uuid) -> Result<bool, anyhow::Error>;
    async fn list_for_client(&self, client_id: Uuid) -> Result<Vec<CouponView>, anyhow::Error>;

    /// Atomically: lock account, load offer, apply domain rule, write ledger +
    /// attribution + balance, bump quota, emit outbox row, commit.
    /// Returns `RedeemError` for business-rule rejections, `anyhow::Error` for
    /// infrastructure failures (connection loss, constraint violation on write).
    async fn redeem(
        &self,
        client_id: Uuid,
        offer_id: Uuid,
        now: DateTime<Utc>,
    ) -> Result<CouponView, RedeemFailure>;
}

#[async_trait]
pub trait NotificationRepository: Send + Sync {
    async fn list_for_client(&self, client_id: Uuid) -> Result<Vec<Notification>, anyhow::Error>;
    async fn mark_as_read(
        &self,
        client_id: Uuid,
        notification_id: Uuid,
        read_at: DateTime<Utc>,
    ) -> Result<bool, anyhow::Error>;
}

#[derive(Debug, serde::Serialize)]
#[serde(rename_all = "camelCase")]
pub struct AccountProfile {
    pub id: Uuid,
    pub client_id: Uuid,
    pub balance: i64,
    pub lifetime_points: i64,
    pub tier: String,
}

#[derive(Debug)]
pub enum RedeemFailure {
    Rule(RedeemError),    // 409 / 422 — clean business rejection
    OfferNotFound,        // 404
    Infra(anyhow::Error), // 500
}

impl From<sqlx::Error> for RedeemFailure {
    fn from(e: sqlx::Error) -> Self {
        RedeemFailure::Infra(e.into())
    }
}
