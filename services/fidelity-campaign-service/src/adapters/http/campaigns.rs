use axum::{
    extract::{Path, State},
    http::{HeaderMap, StatusCode},
    response::{IntoResponse, Response},
    Json,
};
use serde_json::json;
use uuid::Uuid;

use crate::adapters::http::{auth::authorize_admin, state::AppState};
use crate::domain::promotions::CampaignInput;

fn campaign_error_response(error: anyhow::Error, action: &str) -> Response {
    let duplicate_code = error.chain().any(|cause| {
        cause
            .downcast_ref::<sqlx::Error>()
            .is_some_and(|error| matches!(error, sqlx::Error::Database(db) if db.code().as_deref() == Some("23505")))
    });
    if duplicate_code {
        return (
            StatusCode::CONFLICT,
            Json(json!({"message": "A campaign with this code already exists"})),
        )
            .into_response();
    }

    let referenced_campaign = error.chain().any(|cause| {
        cause
            .downcast_ref::<sqlx::Error>()
            .is_some_and(|error| matches!(error, sqlx::Error::Database(db) if db.code().as_deref() == Some("23503")))
    });
    if referenced_campaign {
        return (
            StatusCode::CONFLICT,
            Json(json!({"message": "This campaign cannot be deleted while linked offers have redemption records"})),
        )
            .into_response();
    }

    tracing::error!("campaign {action} failed: {error:?}");
    (
        StatusCode::INTERNAL_SERVER_ERROR,
        Json(json!({"message": "Internal error"})),
    )
        .into_response()
}

fn validate(input: &CampaignInput) -> Result<(), &'static str> {
    if input.code.trim().is_empty() {
        return Err("Campaign code is required");
    }
    if input.code.trim().len() > 50 {
        return Err("Campaign code must be 50 characters or fewer");
    }
    if input.name.trim().is_empty() {
        return Err("Campaign name is required");
    }
    if input.name.chars().count() > 200 {
        return Err("Campaign name must be 200 characters or fewer");
    }
    if input
        .description
        .as_ref()
        .is_some_and(|value| value.len() > 500)
    {
        return Err("Campaign description must be 500 characters or fewer");
    }
    if input.trigger.trim().is_empty() {
        return Err("Campaign trigger is required");
    }
    if input.trigger.chars().count() > 200 {
        return Err("Campaign trigger must be 200 characters or fewer");
    }
    if input
        .start_date
        .zip(input.end_date)
        .is_some_and(|(start, end)| end <= start)
    {
        return Err("End date must be after start date");
    }
    if !matches!(
        input.status.as_str(),
        "PLANIFIEE" | "EN_COURS" | "TERMINEE" | "ANNULEE"
    ) {
        return Err("Unsupported campaign status");
    }
    Ok(())
}

pub async fn list_campaigns(State(state): State<AppState>, headers: HeaderMap) -> Response {
    if let Err(status) = authorize_admin(&headers) {
        return status.into_response();
    }
    match state.campaigns.list().await {
        Ok(items) => Json(items).into_response(),
        Err(error) => {
            tracing::error!("campaign list failed: {error:?}");
            (
                StatusCode::INTERNAL_SERVER_ERROR,
                Json(json!({"message": "Internal error"})),
            )
                .into_response()
        }
    }
}

pub async fn create_campaign(
    State(state): State<AppState>,
    headers: HeaderMap,
    Json(input): Json<CampaignInput>,
) -> Response {
    if let Err(status) = authorize_admin(&headers) {
        return status.into_response();
    }
    if let Err(message) = validate(&input) {
        return (
            StatusCode::UNPROCESSABLE_ENTITY,
            Json(json!({"message": message})),
        )
            .into_response();
    }
    match state.campaigns.create(input).await {
        Ok(campaign) => (StatusCode::CREATED, Json(campaign)).into_response(),
        Err(error) => campaign_error_response(error, "create"),
    }
}

pub async fn update_campaign(
    State(state): State<AppState>,
    Path(id): Path<Uuid>,
    headers: HeaderMap,
    Json(input): Json<CampaignInput>,
) -> Response {
    if let Err(status) = authorize_admin(&headers) {
        return status.into_response();
    }
    if let Err(message) = validate(&input) {
        return (
            StatusCode::UNPROCESSABLE_ENTITY,
            Json(json!({"message": message})),
        )
            .into_response();
    }
    match state.campaigns.update(id, input).await {
        Ok(Some(campaign)) => Json(campaign).into_response(),
        Ok(None) => (
            StatusCode::NOT_FOUND,
            Json(json!({"message": "Campaign not found"})),
        )
            .into_response(),
        Err(error) => campaign_error_response(error, "update"),
    }
}

pub async fn delete_campaign(
    State(state): State<AppState>,
    Path(id): Path<Uuid>,
    headers: HeaderMap,
) -> Response {
    if let Err(status) = authorize_admin(&headers) {
        return status.into_response();
    }

    match state.campaigns.delete(id).await {
        Ok(true) => StatusCode::NO_CONTENT.into_response(),
        Ok(false) => (
            StatusCode::NOT_FOUND,
            Json(json!({"message": "Campaign not found"})),
        )
            .into_response(),
        Err(error) => campaign_error_response(error, "delete"),
    }
}
