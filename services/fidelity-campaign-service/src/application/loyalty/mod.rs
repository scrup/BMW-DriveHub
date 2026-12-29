//! Loyalty use cases coordinate domain decisions with repository and event-bus ports.

// src/application/loyalty/mod.rs
pub mod list_coupons;
pub mod redeem_coupon;

use crate::ports::repositories::{AccountProfile, CouponRepository};
use std::sync::Arc;
use uuid::Uuid;

pub struct EnsureAccount {
    pub coupons: Arc<dyn CouponRepository>,
}

pub struct DeleteAccount {
    pub coupons: Arc<dyn CouponRepository>,
}

impl DeleteAccount {
    pub async fn execute(&self, client_id: Uuid) -> Result<bool, anyhow::Error> {
        self.coupons.delete_account(client_id).await
    }
}

impl EnsureAccount {
    pub async fn execute(&self, client_id: Uuid) -> Result<(AccountProfile, bool), anyhow::Error> {
        self.coupons.ensure_account(client_id).await
    }
}
