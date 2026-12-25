// src/adapters/http/state.rs
use crate::application::loyalty::{list_coupons::ListCoupons, redeem_coupon::RedeemCoupon, EnsureAccount};
use crate::application::promotions::CampaignService;
use crate::ports::repositories::CampaignRepository;
use crate::ports::repositories::CouponRepository;
use std::sync::Arc;

#[derive(Clone)]
pub struct AppState {
    pub list_coupons: Arc<ListCoupons>,
    pub redeem_coupon: Arc<RedeemCoupon>,
    pub ensure_account: Arc<EnsureAccount>,
    pub campaigns: Arc<CampaignService>,
    // or just `pub coupons: Arc<dyn CouponRepository>` — either works
}

impl AppState {
    pub fn from_repo(
        coupons: Arc<dyn CouponRepository>,
        campaigns: Arc<dyn CampaignRepository>,
    ) -> Self {
        Self {
            ensure_account: Arc::new(EnsureAccount { coupons: coupons.clone() }),
            list_coupons: Arc::new(ListCoupons {
                coupons: coupons.clone(),
            }),
            redeem_coupon: Arc::new(RedeemCoupon { coupons }),
            campaigns: Arc::new(CampaignService { campaigns }),
        }
    }
}
