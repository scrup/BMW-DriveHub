-- Minimal base schema for a fresh local Car Platform database.
-- Existing installations keep their tables; these are created only when absent.
CREATE TABLE IF NOT EXISTS compte_fidelite (
    id UUID PRIMARY KEY,
    client_id UUID NOT NULL UNIQUE,
    solde_points BIGINT NOT NULL DEFAULT 0,
    cumul_points_gagnes BIGINT NOT NULL DEFAULT 0,
    niveau TEXT NOT NULL DEFAULT 'BRONZE',
    date_creation TIMESTAMPTZ NOT NULL DEFAULT now(),
    date_mise_a_jour TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS niveau_fidelite (
    niveau TEXT PRIMARY KEY,
    seuil_min BIGINT NOT NULL,
    multiplicateur NUMERIC(4, 2) NOT NULL,
    ordre SMALLINT NOT NULL UNIQUE
);

INSERT INTO niveau_fidelite (niveau, seuil_min, multiplicateur, ordre)
VALUES ('BRONZE', 0, 1.00, 1), ('ARGENT', 1000, 1.25, 2),
       ('OR', 5000, 1.50, 3), ('PLATINE', 15000, 2.00, 4)
ON CONFLICT (niveau) DO NOTHING;

CREATE TABLE IF NOT EXISTS offre (
    id UUID PRIMARY KEY,
    nom TEXT NOT NULL,
    description TEXT,
    valeur_reduction DOUBLE PRECISION,
    cout_en_points BIGINT NOT NULL DEFAULT 0,
    statut TEXT NOT NULL DEFAULT 'INACTIVE'
);

CREATE TABLE IF NOT EXISTS campagne (
    id UUID PRIMARY KEY,
    code TEXT NOT NULL UNIQUE,
    nom TEXT NOT NULL,
    description TEXT,
    declencheur TEXT NOT NULL DEFAULT 'MANUAL',
    date_debut TIMESTAMPTZ,
    date_fin TIMESTAMPTZ,
    statut TEXT NOT NULL DEFAULT 'BROUILLON',
    segment_cible TEXT
);

CREATE TABLE IF NOT EXISTS attribution_offre (
    id UUID PRIMARY KEY,
    offre_id UUID NOT NULL REFERENCES offre(id),
    compte_id UUID NOT NULL REFERENCES compte_fidelite(id) ON DELETE CASCADE,
    code TEXT NOT NULL UNIQUE,
    date_attribution TIMESTAMPTZ NOT NULL DEFAULT now(),
    date_expiration TIMESTAMPTZ NOT NULL,
    statut TEXT NOT NULL DEFAULT 'ATTRIBUEE'
);

CREATE TABLE IF NOT EXISTS transaction_points (
    id UUID PRIMARY KEY,
    compte_id UUID NOT NULL REFERENCES compte_fidelite(id) ON DELETE CASCADE,
    transaction_origine_id UUID REFERENCES transaction_points(id),
    type TEXT NOT NULL,
    points BIGINT NOT NULL,
    motif TEXT NOT NULL,
    reference_id TEXT,
    date_transaction TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS outbox_events (
    id UUID PRIMARY KEY,
    event_type TEXT NOT NULL,
    aggregate_type TEXT NOT NULL,
    aggregate_id TEXT NOT NULL,
    payload JSONB NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    published_at TIMESTAMPTZ
);
