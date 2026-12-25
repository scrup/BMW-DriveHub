//! Axum adapter: routes, request/response DTOs, and HTTP error mapping.

// src/adapters/http/mod.rs
pub mod auth;
pub mod campaigns;
pub mod coupons;
pub mod state;

use axum::{
    routing::{get, post},
    Router,
};
use sqlx::PgPool;
use std::sync::Arc;
use tower_http::trace::TraceLayer;

use crate::adapters::postgres::campaigns::PgCampaignRepository;
use crate::adapters::postgres::loyalty::PgCouponRepository;
use crate::ports::repositories::{CampaignRepository, CouponRepository};
use state::AppState;

pub fn build_router(pool: PgPool) -> Router {
    // Wire the port to the adapter.
    let coupons: Arc<dyn CouponRepository> = Arc::new(PgCouponRepository::new(pool.clone()));
    let campaigns: Arc<dyn CampaignRepository> = Arc::new(PgCampaignRepository::new(pool));
    let state = AppState::from_repo(coupons, campaigns);

    Router::new()
        .route("/health", get(health))
        .route("/api/users/{client_id}/coupons", get(coupons::list_coupons))
        .route("/api/users/{client_id}/onboarding", post(coupons::onboard_client))
        .route(
            "/api/users/{client_id}/coupons/redeem",
            post(coupons::redeem_coupon),
        )
        .route(
            "/api/campaigns",
            get(campaigns::list_campaigns).post(campaigns::create_campaign),
        )
        .route(
            "/api/campaigns/{id}",
            axum::routing::put(campaigns::update_campaign).delete(campaigns::delete_campaign),
        )
        .with_state(state)
        .layer(TraceLayer::new_for_http())
}

async fn health() -> &'static str {
    "ok"
}
