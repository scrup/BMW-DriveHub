use std::sync::Arc;
use uuid::Uuid;

use crate::domain::notifications::Notification;
use crate::ports::repositories::NotificationRepository;

pub struct NotificationService {
    pub notifications: Arc<dyn NotificationRepository>,
}

impl NotificationService {
    pub async fn list_for_client(
        &self,
        client_id: Uuid,
    ) -> Result<Vec<Notification>, anyhow::Error> {
        self.notifications.list_for_client(client_id).await
    }

    pub async fn mark_as_read(
        &self,
        client_id: Uuid,
        notification_id: Uuid,
        read_at: chrono::DateTime<chrono::Utc>,
    ) -> Result<bool, anyhow::Error> {
        self.notifications
            .mark_as_read(client_id, notification_id, read_at)
            .await
    }
}
