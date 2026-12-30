// src/adapters/postgres/loyalty.rs
use async_trait::async_trait;
use chrono::{DateTime, Utc};
use sqlx::{PgPool, Row};
use uuid::Uuid;

use crate::domain::loyalty::{rules, Account, CouponView};
use crate::domain::promotions::{
    LoyaltyTierInput, LoyaltyTierLevel, ManagedOffer, Offer, OfferInput,
};
use crate::ports::repositories::{
    AccountProfile, CouponRepository, LoyaltyManagementRepository, RedeemFailure,
};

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

fn generate_code() -> String {
    const ALPHABET: &[u8] = b"ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
    let bytes = Uuid::new_v4();
    let random = bytes.as_bytes();
    let chars: Vec<char> = random[..8]
        .iter()
        .map(|byte| ALPHABET[usize::from(*byte) % ALPHABET.len()] as char)
        .collect();

    format!("{}{}{}{}-{}{}{}{}", chars[0], chars[1], chars[2], chars[3], chars[4], chars[5], chars[6], chars[7])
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
                'SERVICE'::text AS "category!: String",
                o.cout_en_points AS "points_cost!: i64",
                COALESCE(o.valeur_reduction, o.cout_en_points * 0.02)::double precision AS "value_tnd!: f64",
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
            SELECT id, solde_points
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
            balance: acct_row.solde_points,
        };

        // 2. Load the offer.
        let offer_row = sqlx::query!(
            r#"
            SELECT id, nom, cout_en_points,
                   valeur_reduction::double precision AS valeur_reduction,
                   statut
            FROM offre WHERE id = $1
            "#,
            offer_id
        )
        .fetch_optional(&mut *tx)
        .await?
        .ok_or(RedeemFailure::OfferNotFound)?;

        let is_active = offer_row.statut == "ACTIVE";

        let offer = Offer {
            id: offer_row.id,
            name: offer_row.nom.clone(),
            points_cost: offer_row.cout_en_points,
            value_tnd: offer_row.valeur_reduction,
            is_active,
        };

        // 3. Apply the domain rule — this is what turns a 200 into a 409/422.
        rules::can_redeem(&account, &offer).map_err(RedeemFailure::Rule)?;

        // 4. Persist: ledger, balance, attribution, quota — all in the same tx.
        let attribution_id = Uuid::new_v4();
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

        // Check for an existing code first, then let the unique constraint
        // arbitrate races with other redemptions. ON CONFLICT keeps the
        // transaction usable so a collision can be retried safely.
        let mut issued_code = None;
        for _ in 0..10 {
            let candidate = generate_code();
            let already_exists = sqlx::query_scalar::<_, bool>(
                "SELECT EXISTS (SELECT 1 FROM attribution_offre WHERE code = $1)",
            )
            .bind(&candidate)
            .fetch_one(&mut *tx)
            .await?;
            if already_exists {
                continue;
            }

            let inserted = sqlx::query_scalar::<_, String>(
                r#"INSERT INTO attribution_offre
                   (id, offre_id, compte_id, code, date_attribution, date_expiration, statut)
                   VALUES ($1, $2, $3, $4, $5, $6, 'ATTRIBUEE')
                   ON CONFLICT (code) DO NOTHING
                   RETURNING code"#,
            )
            .bind(attribution_id)
            .bind(offer.id)
            .bind(account.id)
            .bind(&candidate)
            .bind(now)
            .bind(expires_at)
            .fetch_optional(&mut *tx)
            .await?;

            if let Some(code) = inserted {
                issued_code = Some(code);
                break;
            }
        }
        let code = issued_code.ok_or_else(|| {
            RedeemFailure::Infra(anyhow::anyhow!(
                "could not generate a unique coupon code after 10 attempts"
            ))
        })?;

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
            category: "SERVICE",
            points_cost: offer.points_cost,
            value_tnd,
            status: "ACTIVE",
            issued_at: now,
            expires_at,
        })
    }
}

#[async_trait]
impl LoyaltyManagementRepository for PgCouponRepository {
    async fn list_offers(&self, include_inactive: bool) -> Result<Vec<ManagedOffer>, anyhow::Error> {
        let rows = sqlx::query(
            r#"SELECT id, nom, description,
                      COALESCE(valeur_reduction, cout_en_points * 0.02)::double precision AS value_tnd,
                      cout_en_points, statut
               FROM offre
               WHERE ($1 OR statut = 'ACTIVE')
               ORDER BY nom"#,
        )
        .bind(include_inactive)
        .fetch_all(&self.pool)
        .await?;

        rows.into_iter()
            .map(|row| {
                Ok(ManagedOffer {
                    id: row.try_get("id")?,
                    name: row.try_get("nom")?,
                    description: row.try_get("description")?,
                    value_tnd: row.try_get("value_tnd")?,
                    points_cost: row.try_get("cout_en_points")?,
                    status: row.try_get("statut")?,
                })
            })
            .collect()
    }

    async fn create_offer(&self, input: OfferInput) -> Result<ManagedOffer, anyhow::Error> {
        let row = sqlx::query(
            r#"INSERT INTO offre (id, nom, description, valeur_reduction, cout_en_points, statut)
               VALUES ($1, $2, $3, $4, $5, $6)
               RETURNING id, nom, description,
                         COALESCE(valeur_reduction, cout_en_points * 0.02)::double precision AS value_tnd,
                         cout_en_points, statut"#,
        )
        .bind(Uuid::new_v4())
        .bind(input.name)
        .bind(input.description)
        .bind(input.value_tnd)
        .bind(input.points_cost)
        .bind(input.status)
        .fetch_one(&self.pool)
        .await?;

        Ok(ManagedOffer {
            id: row.try_get("id")?,
            name: row.try_get("nom")?,
            description: row.try_get("description")?,
            value_tnd: row.try_get("value_tnd")?,
            points_cost: row.try_get("cout_en_points")?,
            status: row.try_get("statut")?,
        })
    }

    async fn update_offer(
        &self,
        id: Uuid,
        input: OfferInput,
    ) -> Result<Option<ManagedOffer>, anyhow::Error> {
        let row = sqlx::query(
            r#"UPDATE offre
               SET nom = $2, description = $3, valeur_reduction = $4,
                   cout_en_points = $5, statut = $6
               WHERE id = $1
               RETURNING id, nom, description,
                         COALESCE(valeur_reduction, cout_en_points * 0.02)::double precision AS value_tnd,
                         cout_en_points, statut"#,
        )
        .bind(id)
        .bind(input.name)
        .bind(input.description)
        .bind(input.value_tnd)
        .bind(input.points_cost)
        .bind(input.status)
        .fetch_optional(&self.pool)
        .await?;

        row.map(|row| {
            Ok(ManagedOffer {
                id: row.try_get("id")?,
                name: row.try_get("nom")?,
                description: row.try_get("description")?,
                value_tnd: row.try_get("value_tnd")?,
                points_cost: row.try_get("cout_en_points")?,
                status: row.try_get("statut")?,
            })
        })
        .transpose()
    }

    async fn delete_offer(&self, id: Uuid) -> Result<bool, anyhow::Error> {
        let result = sqlx::query("DELETE FROM offre WHERE id = $1")
            .bind(id)
            .execute(&self.pool)
            .await?;
        Ok(result.rows_affected() > 0)
    }

    async fn list_tiers(&self) -> Result<Vec<LoyaltyTierLevel>, anyhow::Error> {
        let rows = sqlx::query(
            r#"SELECT niveau, seuil_min, multiplicateur::double precision AS multiplier, ordre::integer AS ordre
               FROM niveau_fidelite ORDER BY ordre"#,
        )
        .fetch_all(&self.pool)
        .await?;

        rows.into_iter()
            .map(|row| {
                Ok(LoyaltyTierLevel {
                    tier: row.try_get("niveau")?,
                    min_points: row.try_get("seuil_min")?,
                    multiplier: row.try_get("multiplier")?,
                    order: row.try_get("ordre")?,
                })
            })
            .collect()
    }

    async fn update_tiers(
        &self,
        tiers: Vec<LoyaltyTierInput>,
    ) -> Result<Vec<LoyaltyTierLevel>, anyhow::Error> {
        const EXPECTED: [&str; 4] = ["BRONZE", "ARGENT", "OR", "PLATINE"];
        if tiers.len() != EXPECTED.len()
            || tiers.iter().zip(EXPECTED).any(|(tier, expected)| tier.tier != expected)
            || tiers[0].min_points != 0
            || tiers.iter().any(|tier| {
                tier.min_points < 0
                    || !tier.multiplier.is_finite()
                    || !(1.0..=99.99).contains(&tier.multiplier)
                    || (tier.multiplier * 100.0).fract().abs() > 0.0001
            })
            || tiers.windows(2).any(|pair| pair[0].min_points >= pair[1].min_points)
        {
            anyhow::bail!("tier thresholds must start at Bronze 0, increase strictly by tier, and use valid multipliers");
        }

        let mut tx = self.pool.begin().await?;
        sqlx::query("SELECT niveau FROM niveau_fidelite ORDER BY ordre FOR UPDATE")
            .fetch_all(&mut *tx)
            .await?;

        for tier in tiers {
            sqlx::query(
                "UPDATE niveau_fidelite SET seuil_min = $2, multiplicateur = $3 WHERE niveau = $1",
            )
            .bind(&tier.tier)
            .bind(tier.min_points)
            .bind(tier.multiplier)
            .execute(&mut *tx)
            .await?;
        }

        sqlx::query(
            r#"UPDATE compte_fidelite AS account
               SET niveau = (
                   SELECT level.niveau
                   FROM niveau_fidelite AS level
                   WHERE level.seuil_min <= account.cumul_points_gagnes
                   ORDER BY level.seuil_min DESC
                   LIMIT 1
               ),
               date_mise_a_jour = now()"#,
        )
        .execute(&mut *tx)
        .await?;

        tx.commit().await?;
        self.list_tiers().await
    }
}
