// src/domain/loyalty/rules.rs
use super::{Account, RedeemError};
use crate::domain::promotions::Offer;

/// The one place that decides "can this account redeem this offer?".
/// Called by the Postgres adapter inside the DB transaction after loading both.
pub fn can_redeem(account: &Account, offer: &Offer) -> Result<(), RedeemError> {
    if !offer.is_active {
        return Err(RedeemError::OfferNotActive);
    }
    if let Some(required) = offer.min_tier {
        if account.tier < required {
            return Err(RedeemError::TierNotEligible { required, current: account.tier });
        }
    }
    if account.balance < offer.points_cost {
        return Err(RedeemError::InsufficientPoints {
            needed: offer.points_cost,
            available: account.balance,
        });
    }
    if offer.quota_exhausted() {
        return Err(RedeemError::QuotaExhausted);
    }
    Ok(())
}