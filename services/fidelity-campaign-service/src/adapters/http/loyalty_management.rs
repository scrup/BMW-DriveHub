use axum::{
    extract::{Path, State},
    http::{HeaderMap, StatusCode},
    response::{IntoResponse, Response},
    Json,
};
use serde::Deserialize;
use serde_json::json;
use uuid::Uuid;

use crate::adapters::http::{auth::{authorize_admin, authorize_authenticated}, state::AppState};
use crate::domain::promotions::{LoyaltyTierInput, OfferInput};

const OFFER_STATUSES: [&str; 2] = ["ACTIVE", "INACTIVE"];
const TIERS: [&str; 4] = ["BRONZE", "ARGENT", "OR", "PLATINE"];

fn validate_offer(input: &OfferInput) -> Result<(), &'static str> {
    if input.name.trim().is_empty() || input.name.chars().count() > 200 {
        return Err("Offer name must contain 1 to 200 characters");
    }
    if input.description.as_ref().is_some_and(|value| value.chars().count() > 1000) {
        return Err("Offer description must be 1000 characters or fewer");
    }
    if !input.value_tnd.is_finite() || input.value_tnd < 0.0 {
        return Err("Offer value must be a non-negative TND amount");
    }
    if input.points_cost <= 0 {
        return Err("Offer points cost must be greater than zero");
    }
    if !OFFER_STATUSES.contains(&input.status.as_str()) {
        return Err("Unsupported offer status");
    }
    Ok(())
}

fn validate_tiers(tiers: &[LoyaltyTierInput]) -> Result<(), &'static str> {
    if tiers.len() != TIERS.len() || tiers.iter().zip(TIERS).any(|(tier, expected)| tier.tier != expected) {
        return Err("All four tiers must be provided in Bronze, Silver, Gold, Platinum order");
    }
    if tiers[0].min_points != 0 {
        return Err("Bronze must start at 0 points");
    }
    for (index, tier) in tiers.iter().enumerate() {
        if tier.min_points < 0 {
            return Err("Tier thresholds cannot be negative");
        }
        if !tier.multiplier.is_finite()
            || !(1.0..=99.99).contains(&tier.multiplier)
            || (tier.multiplier * 100.0).fract().abs() > 0.0001
        {
            return Err("Tier multipliers must be between 1.00 and 99.99 with at most two decimal places");
        }
        if index > 0 && tiers[index - 1].min_points >= tier.min_points {
            return Err("Each tier must start above the previous tier's threshold");
        }
    }
    Ok(())
}

fn internal_error(action: &str, error: anyhow::Error) -> Response {
    let referenced_offer = error.chain().any(|cause| {
        cause.downcast_ref::<sqlx::Error>().is_some_and(|error| {
            matches!(error, sqlx::Error::Database(db) if db.code().as_deref() == Some("23503"))
        })
    });
    if referenced_offer {
        return (StatusCode::CONFLICT, Json(json!({"message": "This offer has already been redeemed and cannot be deleted"}))).into_response();
    }
    tracing::error!("loyalty management {action} failed: {error:?}");
    (StatusCode::INTERNAL_SERVER_ERROR, Json(json!({"message": "Internal error"}))).into_response()
}

pub async fn list_active_offers(State(state): State<AppState>, headers: HeaderMap) -> Response {
    if let Err(status) = authorize_authenticated(&headers) { return status.into_response(); }
    match state.loyalty_management.list_offers(false).await {
        Ok(items) => Json(items).into_response(),
        Err(error) => internal_error("active offer list", error),
    }
}

pub async fn list_offers(State(state): State<AppState>, headers: HeaderMap) -> Response {
    if let Err(status) = authorize_admin(&headers) { return status.into_response(); }
    match state.loyalty_management.list_offers(true).await {
        Ok(items) => Json(items).into_response(),
        Err(error) => internal_error("offer list", error),
    }
}

pub async fn create_offer(State(state): State<AppState>, headers: HeaderMap, Json(input): Json<OfferInput>) -> Response {
    if let Err(status) = authorize_admin(&headers) { return status.into_response(); }
    if let Err(message) = validate_offer(&input) {
        return (StatusCode::UNPROCESSABLE_ENTITY, Json(json!({"message": message}))).into_response();
    }
    match state.loyalty_management.create_offer(input).await {
        Ok(offer) => (StatusCode::CREATED, Json(offer)).into_response(),
        Err(error) => internal_error("offer create", error),
    }
}

pub async fn update_offer(State(state): State<AppState>, Path(id): Path<Uuid>, headers: HeaderMap, Json(input): Json<OfferInput>) -> Response {
    if let Err(status) = authorize_admin(&headers) { return status.into_response(); }
    if let Err(message) = validate_offer(&input) {
        return (StatusCode::UNPROCESSABLE_ENTITY, Json(json!({"message": message}))).into_response();
    }
    match state.loyalty_management.update_offer(id, input).await {
        Ok(Some(offer)) => Json(offer).into_response(),
        Ok(None) => (StatusCode::NOT_FOUND, Json(json!({"message": "Offer not found"}))).into_response(),
        Err(error) => internal_error("offer update", error),
    }
}

pub async fn delete_offer(State(state): State<AppState>, Path(id): Path<Uuid>, headers: HeaderMap) -> Response {
    if let Err(status) = authorize_admin(&headers) { return status.into_response(); }
    match state.loyalty_management.delete_offer(id).await {
        Ok(true) => StatusCode::NO_CONTENT.into_response(),
        Ok(false) => (StatusCode::NOT_FOUND, Json(json!({"message": "Offer not found"}))).into_response(),
        Err(error) => internal_error("offer delete", error),
    }
}

pub async fn list_tiers(State(state): State<AppState>, headers: HeaderMap) -> Response {
    if let Err(status) = authorize_authenticated(&headers) { return status.into_response(); }
    match state.loyalty_management.list_tiers().await {
        Ok(items) => Json(items).into_response(),
        Err(error) => internal_error("tier list", error),
    }
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct UpdateTiersBody { pub tiers: Vec<LoyaltyTierInput> }

pub async fn update_tiers(State(state): State<AppState>, headers: HeaderMap, Json(body): Json<UpdateTiersBody>) -> Response {
    if let Err(status) = authorize_admin(&headers) { return status.into_response(); }
    if let Err(message) = validate_tiers(&body.tiers) {
        return (StatusCode::UNPROCESSABLE_ENTITY, Json(json!({"message": message}))).into_response();
    }
    match state.loyalty_management.update_tiers(body.tiers).await {
        Ok(items) => Json(items).into_response(),
        Err(error) => internal_error("tier update", error),
    }
}

#[cfg(test)]
mod tests {
    use super::{validate_offer, OFFER_STATUSES};
    use crate::domain::promotions::OfferInput;

    fn offer_with_status(status: &str) -> OfferInput {
        OfferInput {
            name: "Test offer".to_owned(),
            description: None,
            value_tnd: 10.0,
            points_cost: 100,
            status: status.to_owned(),
        }
    }

    #[test]
    fn offer_status_accepts_only_active_and_inactive() {
        for status in OFFER_STATUSES {
            assert!(validate_offer(&offer_with_status(status)).is_ok());
        }

        for status in ["BROUILLON", "SUSPENDUE", "EXPIREE", "USED", "active"] {
            assert!(validate_offer(&offer_with_status(status)).is_err());
        }
    }
}
