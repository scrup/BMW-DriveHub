use std::sync::Arc;
use uuid::Uuid;

use crate::domain::promotions::{LoyaltyTierInput, LoyaltyTierLevel, ManagedOffer, OfferInput};
use crate::ports::repositories::LoyaltyManagementRepository;

pub struct LoyaltyManagementService {
    pub repository: Arc<dyn LoyaltyManagementRepository>,
}

impl LoyaltyManagementService {
    pub async fn list_offers(&self, include_inactive: bool) -> anyhow::Result<Vec<ManagedOffer>> {
        self.repository.list_offers(include_inactive).await
    }

    pub async fn create_offer(&self, input: OfferInput) -> anyhow::Result<ManagedOffer> {
        self.repository.create_offer(input).await
    }

    pub async fn update_offer(&self, id: Uuid, input: OfferInput) -> anyhow::Result<Option<ManagedOffer>> {
        self.repository.update_offer(id, input).await
    }

    pub async fn delete_offer(&self, id: Uuid) -> anyhow::Result<bool> {
        self.repository.delete_offer(id).await
    }

    pub async fn list_tiers(&self) -> anyhow::Result<Vec<LoyaltyTierLevel>> {
        self.repository.list_tiers().await
    }

    pub async fn update_tiers(&self, tiers: Vec<LoyaltyTierInput>) -> anyhow::Result<Vec<LoyaltyTierLevel>> {
        self.repository.update_tiers(tiers).await
    }
}
