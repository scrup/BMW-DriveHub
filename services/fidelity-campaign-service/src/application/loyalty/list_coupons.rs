// src/application/loyalty/list_coupons.rs
use std::sync::Arc;
use uuid::Uuid;
use crate::domain::loyalty::CouponView;
use crate::ports::repositories::CouponRepository;

pub struct ListCoupons {
    pub coupons: Arc<dyn CouponRepository>,
}

impl ListCoupons {
    pub async fn execute(&self, client_id: Uuid) -> anyhow::Result<Vec<CouponView>> {
        self.coupons.list_for_client(client_id).await
    }
}