// src/adapters/http/state.rs
use crate::application::loyalty::{
    list_coupons::ListCoupons, redeem_coupon::RedeemCoupon, DeleteAccount, EnsureAccount,
};
use crate::application::loyalty_management::LoyaltyManagementService;
use crate::application::notifications::NotificationService;
use crate::application::promotions::CampaignService;
use crate::ports::repositories::CampaignRepository;
use crate::ports::repositories::{CouponRepository, LoyaltyManagementRepository, NotificationRepository};
use std::sync::Arc;

#[derive(Clone)]
pub struct AppState {
    pub list_coupons: Arc<ListCoupons>,
    pub redeem_coupon: Arc<RedeemCoupon>,
    pub ensure_account: Arc<EnsureAccount>,
    pub delete_account: Arc<DeleteAccount>,
    pub campaigns: Arc<CampaignService>,
    pub notifications: Arc<NotificationService>,
    pub loyalty_management: Arc<LoyaltyManagementService>,
}

impl AppState {
    pub fn from_repo(
        coupons: Arc<dyn CouponRepository>,
        campaigns: Arc<dyn CampaignRepository>,
        notifications: Arc<dyn NotificationRepository>,
        loyalty_management: Arc<dyn LoyaltyManagementRepository>,
    ) -> Self {
        Self {
            ensure_account: Arc::new(EnsureAccount {
                coupons: coupons.clone(),
            }),
            delete_account: Arc::new(DeleteAccount {
                coupons: coupons.clone(),
            }),
            list_coupons: Arc::new(ListCoupons {
                coupons: coupons.clone(),
            }),
            redeem_coupon: Arc::new(RedeemCoupon { coupons }),
            campaigns: Arc::new(CampaignService { campaigns }),
            notifications: Arc::new(NotificationService { notifications }),
            loyalty_management: Arc::new(LoyaltyManagementService { repository: loyalty_management }),
        }
    }
}
