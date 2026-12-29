use axum::http::{header::HeaderMap, StatusCode};
use uuid::Uuid;

const CLIENT_ID_HEADER: &str = "x-authenticated-client-id";
const ROLE_HEADER: &str = "x-authenticated-role";
const SHARED_SECRET_HEADER: &str = "x-internal-auth-secret";
const SHARED_SECRET_ENV: &str = "AUTH_PROXY_SECRET";

/// Accept only gateway-authenticated client assertions. The gateway must strip
/// incoming copies of these headers, set the client ID from its verified
/// identity, and attach the shared secret on its private connection to this service.
///
/// Missing server configuration fails closed with 503; missing/invalid request
/// identity fails with 401; attempting to address another client fails with 403.
pub fn authorize_coupon_client(
    headers: &HeaderMap,
    requested_client_id: Uuid,
) -> Result<(), StatusCode> {
    authorize_gateway(headers)?;

    let asserted_client_id = headers
        .get(CLIENT_ID_HEADER)
        .and_then(|value| value.to_str().ok())
        .and_then(|value| Uuid::parse_str(value).ok())
        .ok_or(StatusCode::UNAUTHORIZED)?;

    if asserted_client_id != requested_client_id {
        return Err(StatusCode::FORBIDDEN);
    }

    Ok(())
}

/// A client may provision only its own account. An authenticated ADMIN may
/// provision an account for a newly-created user from the back office.
pub fn authorize_account_onboarding(
    headers: &HeaderMap,
    requested_client_id: Uuid,
) -> Result<(), StatusCode> {
    authorize_gateway(headers)?;

    let role = headers
        .get(ROLE_HEADER)
        .and_then(|value| value.to_str().ok());
    if role == Some("ADMIN") {
        return Ok(());
    }

    let asserted_client_id = headers
        .get(CLIENT_ID_HEADER)
        .and_then(|value| value.to_str().ok())
        .and_then(|value| Uuid::parse_str(value).ok())
        .ok_or(StatusCode::UNAUTHORIZED)?;

    if asserted_client_id != requested_client_id {
        return Err(StatusCode::FORBIDDEN);
    }

    Ok(())
}

/// Allows campaign administration only when the trusted gateway asserts ADMIN.
pub fn authorize_admin(headers: &HeaderMap) -> Result<(), StatusCode> {
    authorize_gateway(headers)?;
    let role = headers
        .get(ROLE_HEADER)
        .and_then(|value| value.to_str().ok())
        .ok_or(StatusCode::UNAUTHORIZED)?;
    if role != "ADMIN" {
        return Err(StatusCode::FORBIDDEN);
    }
    Ok(())
}

pub fn authorize_authenticated(headers: &HeaderMap) -> Result<(), StatusCode> {
    authorize_gateway(headers)
}

fn authorize_gateway(headers: &HeaderMap) -> Result<(), StatusCode> {
    let expected_secret =
        std::env::var(SHARED_SECRET_ENV).map_err(|_| StatusCode::SERVICE_UNAVAILABLE)?;
    if expected_secret.is_empty() {
        return Err(StatusCode::SERVICE_UNAVAILABLE);
    }
    let supplied_secret = headers
        .get(SHARED_SECRET_HEADER)
        .and_then(|value| value.to_str().ok())
        .ok_or(StatusCode::UNAUTHORIZED)?;
    if !constant_time_eq(expected_secret.as_bytes(), supplied_secret.as_bytes()) {
        return Err(StatusCode::UNAUTHORIZED);
    }
    Ok(())
}

fn constant_time_eq(expected: &[u8], supplied: &[u8]) -> bool {
    let mut difference = expected.len() ^ supplied.len();
    for index in 0..expected.len().max(supplied.len()) {
        difference |= usize::from(
            expected.get(index).copied().unwrap_or(0) ^ supplied.get(index).copied().unwrap_or(0),
        );
    }
    difference == 0
}
