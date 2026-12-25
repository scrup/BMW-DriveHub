// src/application/loyalty/redeem_coupon.rs
use std::sync::Arc;
use chrono::Utc;
use uuid::Uuid;
use crate::domain::loyalty::CouponView;
use crate::ports::repositories::{CouponRepository, RedeemFailure};

pub struct RedeemCoupon {
    pub coupons: Arc<dyn CouponRepository>,
}

impl RedeemCoupon {
    pub async fn execute(&self, client_id: Uuid, offer_id: Uuid)
        -> Result<CouponView, RedeemFailure>
    {
        self.coupons.redeem(client_id, offer_id, Utc::now()).await
    }
}