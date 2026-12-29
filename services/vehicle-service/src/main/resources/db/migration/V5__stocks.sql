CREATE TABLE catalogue.stocks (
    id uuid PRIMARY KEY,
    modele_id uuid NOT NULL REFERENCES catalogue.modeles_vehicules(id),
    concession_id uuid NOT NULL REFERENCES catalogue.concessions(id),
    quantite_disponible integer NOT NULL DEFAULT 0 CHECK (quantite_disponible >= 0),
    seuil_alerte integer NOT NULL DEFAULT 0 CHECK (seuil_alerte >= 0),
    date_mise_a_jour timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version bigint NOT NULL DEFAULT 0 CHECK (version >= 0),
    CONSTRAINT uk_stocks UNIQUE (modele_id, concession_id)
);
