// src/adapters/http/coupons.rs
use axum::{
    extract::{Path, State},
    http::{HeaderMap, StatusCode},
    response::{IntoResponse, Response},
    Json,
};
use serde_json::json;
use uuid::Uuid;

use crate::adapters::http::auth::{
    authorize_account_onboarding, authorize_admin, authorize_coupon_client,
};
use crate::adapters::http::state::AppState;
use crate::domain::loyalty::RedeemError;
use crate::ports::repositories::RedeemFailure;

#[derive(serde::Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct RedeemBody {
    pub offer_id: Uuid,
}

/// Provision the caller's loyalty account. The gateway-authenticated subject
/// must match the path ID, and the repository insert is idempotent.
pub async fn onboard_client(
    State(state): State<AppState>,
    Path(client_id): Path<Uuid>,
    headers: HeaderMap,
) -> Response {
    if let Err(status) = authorize_account_onboarding(&headers, client_id) {
        return status.into_response();
    }

    match state.ensure_account.execute(client_id).await {
        Ok((account, created)) => (
            if created { StatusCode::CREATED } else { StatusCode::OK },
            Json(account),
        ).into_response(),
        Err(error) => {
            tracing::error!("loyalty account onboarding failed: {error:?}");
            (StatusCode::INTERNAL_SERVER_ERROR, Json(json!({"message": "Internal error"}))).into_response()
        }
    }
}

/// Return the current persisted loyalty balance and tier for the caller.
/// This also provisions a missing account, so the route is safe to retry.
pub async fn get_loyalty_account(
    State(state): State<AppState>,
    Path(client_id): Path<Uuid>,
    headers: HeaderMap,
) -> Response {
    if let Err(status) = authorize_coupon_client(&headers, client_id) {
        return status.into_response();
    }

    match state.ensure_account.execute(client_id).await {
        Ok((account, _created)) => Json(account).into_response(),
        Err(error) => {
            tracing::error!("loyalty account lookup failed: {error:?}");
            (
                StatusCode::INTERNAL_SERVER_ERROR,
                Json(json!({"message": "Internal error"})),
            )
                .into_response()
        }
    }
}

/// Delete a client's loyalty account. Repeated calls are successful and do not
/// expose whether another client's account exists.
pub async fn delete_loyalty_account(
    State(state): State<AppState>,
    Path(client_id): Path<Uuid>,
    headers: HeaderMap,
) -> Response {
    if let Err(status) = authorize_admin(&headers) {
        return status.into_response();
    }

    match state.delete_account.execute(client_id).await {
        Ok(_) => StatusCode::NO_CONTENT.into_response(),
        Err(error) => {
            tracing::error!("loyalty account deletion failed: {error:?}");
            (
                StatusCode::INTERNAL_SERVER_ERROR,
                Json(json!({"message": "Internal error"})),
            )
                .into_response()
        }
    }
}

pub async fn list_coupons(
    State(state): State<AppState>,
    Path(client_id): Path<Uuid>,
    headers: HeaderMap,
) -> Response {
    if let Err(status) = authorize_coupon_client(&headers, client_id) {
        return status.into_response();
    }

    match state.list_coupons.execute(client_id).await {
        Ok(list) => Json(list).into_response(),
        Err(e) => {
            tracing::error!("list_coupons failed: {e:?}");
            (
                StatusCode::INTERNAL_SERVER_ERROR,
                Json(json!({"message": "Internal error"})),
            )
                .into_response()
        }
    }
}

pub async fn redeem_coupon(
    State(state): State<AppState>,
    Path(client_id): Path<Uuid>,
    headers: HeaderMap,
    Json(body): Json<RedeemBody>,
) -> Response {
    if let Err(status) = authorize_coupon_client(&headers, client_id) {
        return status.into_response();
    }

    match state.redeem_coupon.execute(client_id, body.offer_id).await {
        Ok(coupon) => (StatusCode::CREATED, Json(coupon)).into_response(),
        Err(RedeemFailure::OfferNotFound) => (
            StatusCode::NOT_FOUND,
            Json(json!({"message": "Offer not found"})),
        )
            .into_response(),
        Err(RedeemFailure::Rule(RedeemError::InsufficientPoints { needed, available })) => (
            StatusCode::CONFLICT,
            Json(json!({
                "message": format!("Insufficient points: {needed} required, {available} available")
            })),
        )
            .into_response(),
        Err(RedeemFailure::Rule(RedeemError::TierNotEligible { required, current })) => (
            StatusCode::UNPROCESSABLE_ENTITY,
            Json(json!({
                "message": format!("Requires {required:?} tier or above (current: {current:?})")
            })),
        )
            .into_response(),
        Err(RedeemFailure::Rule(RedeemError::OfferNotActive)) => (
            StatusCode::CONFLICT,
            Json(json!({"message": "Offer is not active"})),
        )
            .into_response(),
        Err(RedeemFailure::Rule(RedeemError::QuotaExhausted)) => (
            StatusCode::CONFLICT,
            Json(json!({"message": "Offer quota exhausted"})),
        )
            .into_response(),
        Err(RedeemFailure::Infra(e)) => {
            tracing::error!("redeem_coupon infra error: {e:?}");
            (
                StatusCode::INTERNAL_SERVER_ERROR,
                Json(json!({"message": "Internal error"})),
            )
                .into_response()
        }
    }
}
