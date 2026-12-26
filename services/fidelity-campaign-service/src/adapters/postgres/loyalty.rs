// src/adapters/postgres/loyalty.rs
use async_trait::async_trait;
use chrono::{DateTime, Utc};
use sqlx::{PgPool, Row};
use uuid::Uuid;

use crate::domain::loyalty::{rules, Account, CouponView};
use crate::domain::promotions::{Offer, OfferKind};
use crate::domain::shared::tier::Tier;
use crate::ports::repositories::{AccountProfile, CouponRepository, RedeemFailure};

fn leak_category(category: &str) -> &'static str {
    match category {
        "ACCESSORY" => "ACCESSORY",
        "EXPERIENCE" => "EXPERIENCE",
        _ => "SERVICE",
    }
}

fn leak_status(status: &str) -> &'static str {
    match status {
        "USED" => "USED",
        "EXPIRED" => "EXPIRED",
        _ => "ACTIVE",
    }
}

fn category_from_kind(kind: OfferKind) -> &'static str {
    match kind {
        OfferKind::Event => "EXPERIENCE",
        OfferKind::TestDrive => "ACCESSORY",
        OfferKind::Percentage | OfferKind::Amount | OfferKind::Maintenance | OfferKind::Other => {
            "SERVICE"
        }
    }
}

fn generate_code() -> String {
    format!("BMW-{}", Uuid::new_v4().simple().to_string().to_uppercase())
}

pub struct PgCouponRepository {
    pool: PgPool,
}

impl PgCouponRepository {
    pub fn new(pool: PgPool) -> Self {
        Self { pool }
    }
}

#[async_trait]
impl CouponRepository for PgCouponRepository {
    async fn ensure_account(&self, client_id: Uuid) -> Result<(AccountProfile, bool), anyhow::Error> {
        let inserted = sqlx::query(
            r#"INSERT INTO compte_fidelite
                   (id, client_id, solde_points, cumul_points_gagnes, niveau, date_creation, date_mise_a_jour)
               VALUES ($1, $2, 0, 0, 'BRONZE', now(), now())
               ON CONFLICT (client_id) DO NOTHING"#,
        )
        .bind(Uuid::new_v4())
        .bind(client_id)
        .execute(&self.pool)
        .await?
        .rows_affected() == 1;

        let row = sqlx::query(
            r#"SELECT id, client_id, solde_points, cumul_points_gagnes, niveau
               FROM compte_fidelite WHERE client_id = $1"#,
        )
        .bind(client_id)
        .fetch_one(&self.pool)
        .await?;

        Ok((AccountProfile {
            id: row.try_get("id")?,
            client_id: row.try_get("client_id")?,
            balance: row.try_get("solde_points")?,
            lifetime_points: row.try_get("cumul_points_gagnes")?,
            tier: row.try_get("niveau")?,
        }, inserted))
    }

    async fn delete_account(&self, client_id: Uuid) -> Result<bool, anyhow::Error> {
        let mut tx = self.pool.begin().await?;
        let account_id = sqlx::query_scalar::<_, Uuid>(
            "SELECT id FROM compte_fidelite WHERE client_id = $1 FOR UPDATE",
        )
        .bind(client_id)
        .fetch_optional(&mut *tx)
        .await?;

        let Some(account_id) = account_id else {
            tx.rollback().await?;
            return Ok(false);
        };

        sqlx::query("DELETE FROM attribution_offre WHERE compte_id = $1")
            .bind(account_id)
            .execute(&mut *tx)
            .await?;

        // Clear self-references before removing the account's point ledger.
        sqlx::query(
            r#"UPDATE transaction_points
               SET transaction_origine_id = NULL
               WHERE transaction_origine_id IN (
                   SELECT id FROM transaction_points WHERE compte_id = $1
               )"#,
        )
        .bind(account_id)
        .execute(&mut *tx)
        .await?;
        sqlx::query("DELETE FROM transaction_points WHERE compte_id = $1")
            .bind(account_id)
            .execute(&mut *tx)
            .await?;

        let deleted = sqlx::query("DELETE FROM compte_fidelite WHERE id = $1")
            .bind(account_id)
            .execute(&mut *tx)
            .await?
            .rows_affected()
            == 1;

        tx.commit().await?;
        Ok(deleted)
    }

    async fn list_for_client(&self, client_id: Uuid) -> Result<Vec<CouponView>, anyhow::Error> {
        let rows = sqlx::query!(
            r#"
            SELECT
                a.id AS "id!: Uuid",
                a.code,
                o.nom AS label,
                CASE o.type
                    WHEN 'REMISE_POURCENTAGE'  THEN 'SERVICE'
                    WHEN 'REMISE_MONTANT'      THEN 'SERVICE'
                    WHEN 'AVANTAGE_ENTRETIEN'  THEN 'SERVICE'
                    WHEN 'INVITATION_EVENEMENT' THEN 'EXPERIENCE'
                    WHEN 'OFFRE_ESSAI'         THEN 'ACCESSORY'
                    ELSE 'SERVICE'
                END AS "category!: String",
                o.cout_en_points AS "points_cost!: i64",
                COALESCE(o.valeur_remise, o.cout_en_points * 0.02)::double precision AS "value_tnd!: f64",
                CASE a.statut
                    WHEN 'ATTRIBUEE' THEN 'ACTIVE'
                    WHEN 'UTILISEE'  THEN 'USED'
                    ELSE 'EXPIRED'
                END AS "status!: String",
                a.date_attribution AS "issued_at!: DateTime<Utc>",
                a.date_expiration  AS "expires_at!: DateTime<Utc>"
            FROM attribution_offre a
            JOIN offre o ON o.id = a.offre_id
            JOIN compte_fidelite c ON c.id = a.compte_id
            WHERE c.client_id = $1
              AND a.statut <> 'ANNULEE'
            ORDER BY a.date_attribution DESC
            "#,
            client_id
        ).fetch_all(&self.pool).await?;

        Ok(rows
            .into_iter()
            .map(|r| CouponView {
                id: r.id,
                code: r.code,
                label: r.label,
                category: leak_category(&r.category),
                points_cost: r.points_cost,
                value_tnd: r.value_tnd,
                status: leak_status(&r.status),
                issued_at: r.issued_at,
                expires_at: r.expires_at,
            })
            .collect())
    }

    async fn redeem(
        &self,
        client_id: Uuid,
        offer_id: Uuid,
        now: DateTime<Utc>,
    ) -> Result<CouponView, RedeemFailure> {
        let mut tx = self.pool.begin().await?;

        // 1. Lock the account row.
        let acct_row = sqlx::query!(
            r#"
            SELECT id, client_id, solde_points, cumul_points_gagnes, niveau
            FROM compte_fidelite
            WHERE client_id = $1
            FOR UPDATE
            "#,
            client_id
        )
        .fetch_optional(&mut *tx)
        .await?
        .ok_or(RedeemFailure::OfferNotFound)?; // account not found — treat same as 404

        let account = Account {
            id: acct_row.id,
            client_id: acct_row.client_id,
            balance: acct_row.solde_points,
            lifetime: acct_row.cumul_points_gagnes,
            tier: Tier::from_db(&acct_row.niveau)
                .ok_or_else(|| RedeemFailure::Infra(anyhow::anyhow!("bad tier in DB")))?,
        };

        // 2. Load the offer.
        let offer_row = sqlx::query!(
            r#"
            SELECT id, nom, type, cout_en_points,
                   valeur_remise::double precision AS valeur_remise,
                   niveau_minimum, quota_maximum, quota_utilise,
                   statut, date_debut, date_fin
            FROM offre WHERE id = $1
            "#,
            offer_id
        )
        .fetch_optional(&mut *tx)
        .await?
        .ok_or(RedeemFailure::OfferNotFound)?;

        let is_active = offer_row.statut == "ACTIVE"
            && offer_row.date_debut.map_or(true, |d| d <= now)
            && offer_row.date_fin.map_or(true, |d| d >= now);

        let offer = Offer {
            id: offer_row.id,
            name: offer_row.nom.clone(),
            kind: OfferKind::from_db(&offer_row.r#type),
            points_cost: offer_row.cout_en_points,
            value_tnd: offer_row.valeur_remise,
            min_tier: offer_row.niveau_minimum.as_deref().and_then(Tier::from_db),
            quota_max: offer_row.quota_maximum,
            quota_used: offer_row.quota_utilise,
            is_active,
        };

        // 3. Apply the domain rule — this is what turns a 200 into a 409/422.
        rules::can_redeem(&account, &offer).map_err(RedeemFailure::Rule)?;

        // 4. Persist: ledger, balance, attribution, quota — all in the same tx.
        let attribution_id = Uuid::new_v4();
        let code = generate_code();
        let expires_at = now + chrono::Duration::days(90);

        if offer.points_cost > 0 {
            sqlx::query!(
                r#"INSERT INTO transaction_points
                   (id, compte_id, type, points, motif, reference_id, date_transaction)
                   VALUES ($1, $2, 'UTILISATION', $3, 'REDEMPTION', $4, $5)"#,
                Uuid::new_v4(),
                account.id,
                -offer.points_cost,
                attribution_id.to_string(),
                now
            )
            .execute(&mut *tx)
            .await?;
        }

        sqlx::query!(
            r#"UPDATE compte_fidelite
               SET solde_points = solde_points - $1, date_mise_a_jour = $2
               WHERE id = $3"#,
            offer.points_cost,
            now,
            account.id
        )
        .execute(&mut *tx)
        .await?;

        sqlx::query!(
            r#"INSERT INTO attribution_offre
               (id, offre_id, compte_id, code, date_attribution, date_expiration, statut)
               VALUES ($1, $2, $3, $4, $5, $6, 'ATTRIBUEE')"#,
            attribution_id,
            offer.id,
            account.id,
            code,
            now,
            expires_at
        )
        .execute(&mut *tx)
        .await?;

        sqlx::query!(
            "UPDATE offre SET quota_utilise = quota_utilise + 1 WHERE id = $1",
            offer.id
        )
        .execute(&mut *tx)
        .await?;

        // 5. Outbox — the integration seam, written inside the same tx.
        sqlx::query!(
            r#"INSERT INTO outbox_events
               (id, event_type, aggregate_type, aggregate_id, payload)
               VALUES ($1, 'coupon.issued', 'attribution_offre', $2, $3)"#,
            Uuid::new_v4(),
            attribution_id.to_string(),
            serde_json::json!({
                "attributionId": attribution_id,
                "clientId": client_id,
                "offerId": offer.id,
                "pointsCost": offer.points_cost,
            })
        )
        .execute(&mut *tx)
        .await?;

        tx.commit().await?;

        let value_tnd = offer.effective_value_tnd();
        Ok(CouponView {
            id: attribution_id,
            code,
            label: offer.name,
            category: category_from_kind(offer.kind),
            points_cost: offer.points_cost,
            value_tnd,
            status: "ACTIVE",
            issued_at: now,
            expires_at,
        })
    }
}
