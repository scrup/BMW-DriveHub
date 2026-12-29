use async_trait::async_trait;
use sqlx::{PgPool, Row};
use uuid::Uuid;

use crate::domain::notifications::{campaign_targets_tier, Notification};
use crate::ports::repositories::NotificationRepository;

pub struct PgNotificationRepository {
    pool: PgPool,
}

impl PgNotificationRepository {
    pub fn new(pool: PgPool) -> Self {
        Self { pool }
    }
}

#[async_trait]
impl NotificationRepository for PgNotificationRepository {
    async fn list_for_client(&self, client_id: Uuid) -> Result<Vec<Notification>, anyhow::Error> {
        let mut tx = self.pool.begin().await?;
        let account = sqlx::query("SELECT id, niveau FROM compte_fidelite WHERE client_id = $1")
            .bind(client_id)
            .fetch_optional(&mut *tx)
            .await?
            .ok_or_else(|| anyhow::anyhow!("loyalty account is not provisioned for client"))?;
        let account_id: Uuid = account.try_get("id")?;
        let tier: String = account.try_get("niveau")?;

        let active_campaigns = sqlx::query(
            r#"
            SELECT id, code, nom, description, segment_cible
            FROM campagne
            WHERE statut = 'EN_COURS'
              AND (
                  date_debut IS NULL
                  OR (date_debut AT TIME ZONE 'UTC')::date
                     <= (NOW() AT TIME ZONE 'UTC')::date
              )
              AND (
                  date_fin IS NULL
                  OR (date_fin AT TIME ZONE 'UTC')::date
                     >= (NOW() AT TIME ZONE 'UTC')::date
              )
            "#,
        )
        .fetch_all(&mut *tx)
        .await?;

        for campaign in active_campaigns {
            let target_segment: Option<String> = campaign.try_get("segment_cible")?;
            if !campaign_targets_tier(target_segment.as_deref(), &tier) {
                continue;
            }

            let campaign_id: Uuid = campaign.try_get("id")?;
            let campaign_code: String = campaign.try_get("code")?;
            let campaign_name: String = campaign.try_get("nom")?;
            let description: Option<String> = campaign.try_get("description")?;
            let message = match description.filter(|value| !value.trim().is_empty()) {
                Some(description) => {
                    format!("You are eligible for {campaign_name}: {description}")
                }
                None => format!("You are eligible for campaign {campaign_name} ({campaign_code})."),
            };

            sqlx::query(
                r#"
                INSERT INTO notification (id, compte_id, "type", campagne_id, message)
                VALUES ($1, $2, 'CAMPAGNE_ACTIVE', $3, $4)
                ON CONFLICT (compte_id, campagne_id, "type")
                    WHERE campagne_id IS NOT NULL
                DO NOTHING
                "#,
            )
            .bind(Uuid::new_v4())
            .bind(account_id)
            .bind(campaign_id)
            .bind(message)
            .execute(&mut *tx)
            .await?;
        }

        let rows = sqlx::query(
            r#"
            SELECT id, "type" AS notification_type, campagne_id, message, lu_le, cree_le
            FROM notification
            WHERE compte_id = $1
            ORDER BY cree_le DESC
            LIMIT 50
            "#,
        )
        .bind(account_id)
        .fetch_all(&mut *tx)
        .await?;

        let notifications = rows
            .into_iter()
            .map(|row| {
                Ok(Notification {
                    id: row.try_get("id")?,
                    notification_type: row.try_get("notification_type")?,
                    campaign_id: row.try_get("campagne_id")?,
                    message: row.try_get("message")?,
                    read_at: row.try_get("lu_le")?,
                    created_at: row.try_get("cree_le")?,
                })
            })
            .collect::<Result<Vec<_>, sqlx::Error>>()?;

        tx.commit().await?;
        Ok(notifications)
    }

    async fn mark_as_read(
        &self,
        client_id: Uuid,
        notification_id: Uuid,
        read_at: chrono::DateTime<chrono::Utc>,
    ) -> Result<bool, anyhow::Error> {
        let result = sqlx::query(
            r#"
            UPDATE notification AS n
            SET lu_le = COALESCE(n.lu_le, $3)
            FROM compte_fidelite AS c
            WHERE n.id = $2
              AND n.compte_id = c.id
              AND c.client_id = $1
            "#,
        )
        .bind(client_id)
        .bind(notification_id)
        .bind(read_at)
        .execute(&self.pool)
        .await?;

        Ok(result.rows_affected() > 0)
    }
}
