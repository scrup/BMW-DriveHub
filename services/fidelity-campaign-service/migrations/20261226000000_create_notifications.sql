CREATE OR REPLACE FUNCTION tier_rank(n TEXT) RETURNS INT AS $$
    SELECT CASE n
        WHEN 'BRONZE'  THEN 1
        WHEN 'ARGENT'  THEN 2
        WHEN 'OR'      THEN 3
        WHEN 'PLATINE' THEN 4
        ELSE 0
    END;
$$ LANGUAGE sql IMMUTABLE;

CREATE TABLE IF NOT EXISTS notification (
    id           UUID PRIMARY KEY,
    compte_id    UUID NOT NULL REFERENCES compte_fidelite(id) ON DELETE CASCADE,
    type         TEXT NOT NULL CHECK (type IN ('CAMPAGNE_ACTIVE', 'COUPON_EXPIRING', 'POINTS_EXPIRING')),
    campagne_id  UUID REFERENCES campagne(id) ON DELETE CASCADE,
    message      TEXT NOT NULL,
    lu_le        TIMESTAMPTZ,
    cree_le      TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_notification_compte
    ON notification (compte_id, cree_le DESC);

CREATE INDEX IF NOT EXISTS idx_notification_unread
    ON notification (compte_id) WHERE lu_le IS NULL;

CREATE UNIQUE INDEX IF NOT EXISTS uq_notification_campagne_active
    ON notification (compte_id, campagne_id, type)
    WHERE campagne_id IS NOT NULL;
