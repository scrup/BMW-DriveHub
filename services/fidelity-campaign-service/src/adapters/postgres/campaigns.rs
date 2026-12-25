use async_trait::async_trait;
use sqlx::PgPool;
use uuid::Uuid;

use crate::domain::promotions::{Campaign, CampaignInput};
use crate::ports::repositories::CampaignRepository;

pub struct PgCampaignRepository {
    pool: PgPool,
}

impl PgCampaignRepository {
    pub fn new(pool: PgPool) -> Self {
        Self { pool }
    }
}

#[async_trait]
impl CampaignRepository for PgCampaignRepository {
    async fn list(&self) -> Result<Vec<Campaign>, anyhow::Error> {
        let rows = sqlx::query!(
            r#"
            SELECT id, code AS "code!", nom AS "name!", description, declencheur AS "trigger!",
                   date_debut AS start_date, date_fin AS end_date,
                   statut AS "status!", segment_cible AS target_segment
            FROM campagne
            ORDER BY date_debut DESC NULLS LAST, nom
            "#
        )
        .fetch_all(&self.pool)
        .await?;

        Ok(rows
            .into_iter()
            .map(|row| Campaign {
                id: row.id,
                code: row.code,
                name: row.name,
                description: row.description,
                trigger: row.trigger,
                start_date: row.start_date,
                end_date: row.end_date,
                status: row.status,
                target_segment: row.target_segment,
            })
            .collect())
    }

    async fn create(&self, input: CampaignInput) -> Result<Campaign, anyhow::Error> {
        let id = Uuid::new_v4();
        let row = sqlx::query!(
            r#"
            INSERT INTO campagne (id, code, nom, description, declencheur, date_debut, date_fin, statut, segment_cible)
            VALUES ($1, $2, $3, $4, $5, $6, $7, $8, $9)
            RETURNING id, code AS "code!", nom AS "name!", description, declencheur AS "trigger!",
                      date_debut AS start_date, date_fin AS end_date,
                      statut AS "status!", segment_cible AS target_segment
            "#,
            id,
            input.code,
            input.name,
            input.description,
            input.trigger,
            input.start_date,
            input.end_date,
            input.status,
            input.target_segment,
        )
        .fetch_one(&self.pool)
        .await?;

        Ok(Campaign {
            id: row.id,
            code: row.code,
            name: row.name,
            description: row.description,
            trigger: row.trigger,
            start_date: row.start_date,
            end_date: row.end_date,
            status: row.status,
            target_segment: row.target_segment,
        })
    }

    async fn update(
        &self,
        id: Uuid,
        input: CampaignInput,
    ) -> Result<Option<Campaign>, anyhow::Error> {
        let row = sqlx::query!(
            r#"
            UPDATE campagne
            SET code = $2, nom = $3, description = $4, declencheur = $5,
                date_debut = $6, date_fin = $7, statut = $8, segment_cible = $9
            WHERE id = $1
            RETURNING id, code AS "code!", nom AS "name!", description, declencheur AS "trigger!",
                      date_debut AS start_date, date_fin AS end_date,
                      statut AS "status!", segment_cible AS target_segment
            "#,
            id,
            input.code,
            input.name,
            input.description,
            input.trigger,
            input.start_date,
            input.end_date,
            input.status,
            input.target_segment,
        )
        .fetch_optional(&self.pool)
        .await?;

        Ok(row.map(|row| Campaign {
            id: row.id,
            code: row.code,
            name: row.name,
            description: row.description,
            trigger: row.trigger,
            start_date: row.start_date,
            end_date: row.end_date,
            status: row.status,
            target_segment: row.target_segment,
        }))
    }

    async fn delete(&self, id: Uuid) -> Result<bool, anyhow::Error> {
        let result = sqlx::query!("DELETE FROM campagne WHERE id = $1", id)
            .execute(&self.pool)
            .await?;
        Ok(result.rows_affected() > 0)
    }
}
