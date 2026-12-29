//! Promotion use cases manage campaign workflows and evaluate eligible offers.

use std::sync::Arc;
use uuid::Uuid;

use crate::domain::promotions::{Campaign, CampaignInput};
use crate::ports::repositories::CampaignRepository;

pub struct CampaignService {
    pub campaigns: Arc<dyn CampaignRepository>,
}

impl CampaignService {
    pub async fn list(&self) -> Result<Vec<Campaign>, anyhow::Error> {
        self.campaigns.list().await
    }

    pub async fn create(&self, input: CampaignInput) -> Result<Campaign, anyhow::Error> {
        self.campaigns.create(input).await
    }

    pub async fn update(
        &self,
        id: Uuid,
        input: CampaignInput,
    ) -> Result<Option<Campaign>, anyhow::Error> {
        self.campaigns.update(id, input).await
    }

    pub async fn delete(&self, id: Uuid) -> Result<bool, anyhow::Error> {
        self.campaigns.delete(id).await
    }
}
