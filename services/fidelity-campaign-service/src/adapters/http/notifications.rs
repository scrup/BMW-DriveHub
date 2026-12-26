use axum::{
    extract::{Path, State},
    http::{HeaderMap, StatusCode},
    response::{IntoResponse, Response},
    Json,
};
use serde_json::json;
use uuid::Uuid;

use crate::adapters::http::{auth::authorize_coupon_client, state::AppState};

pub async fn list_notifications(
    State(state): State<AppState>,
    Path(client_id): Path<Uuid>,
    headers: HeaderMap,
) -> Response {
    if let Err(status) = authorize_coupon_client(&headers, client_id) {
        return status.into_response();
    }

    if let Err(error) = state.ensure_account.execute(client_id).await {
        tracing::error!("notification account provisioning failed: {error:?}");
        return (
            StatusCode::INTERNAL_SERVER_ERROR,
            Json(json!({"message": "Internal error"})),
        )
            .into_response();
    }

    match state.notifications.list_for_client(client_id).await {
        Ok(notifications) => Json(notifications).into_response(),
        Err(error) => {
            tracing::error!("notification list failed: {error:?}");
            (
                StatusCode::INTERNAL_SERVER_ERROR,
                Json(json!({"message": "Internal error"})),
            )
                .into_response()
        }
    }
}

pub async fn mark_notification_read(
    State(state): State<AppState>,
    Path((client_id, notification_id)): Path<(Uuid, Uuid)>,
    headers: HeaderMap,
) -> Response {
    if let Err(status) = authorize_coupon_client(&headers, client_id) {
        return status.into_response();
    }

    match state
        .notifications
        .mark_as_read(client_id, notification_id, chrono::Utc::now())
        .await
    {
        Ok(true) => StatusCode::NO_CONTENT.into_response(),
        Ok(false) => (
            StatusCode::NOT_FOUND,
            Json(json!({"message": "Notification not found"})),
        )
            .into_response(),
        Err(error) => {
            tracing::error!("notification read update failed: {error:?}");
            (
                StatusCode::INTERNAL_SERVER_ERROR,
                Json(json!({"message": "Internal error"})),
            )
                .into_response()
        }
    }
}
