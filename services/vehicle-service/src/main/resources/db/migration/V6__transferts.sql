CREATE TABLE catalogue.transferts (
    id uuid PRIMARY KEY,
    exemplaire_id uuid NOT NULL REFERENCES catalogue.exemplaires_vehicules(id),
    origine_id uuid NOT NULL REFERENCES catalogue.concessions(id),
    destination_id uuid NOT NULL REFERENCES catalogue.concessions(id),
    date_demande timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    date_expedition timestamptz,
    date_reception timestamptz,
    statut varchar(30) NOT NULL DEFAULT 'DEMANDE',
    version bigint NOT NULL DEFAULT 0 CHECK (version >= 0),
    CONSTRAINT ck_transferts_trajet CHECK (origine_id <> destination_id),
    CONSTRAINT ck_transferts_statut CHECK (statut IN ('DEMANDE','EXPEDIE','RECEPTIONNE','ANNULE')),
    CONSTRAINT ck_transferts_dates CHECK (
        (statut IN ('DEMANDE','ANNULE') AND date_expedition IS NULL AND date_reception IS NULL)
        OR (statut = 'EXPEDIE' AND date_expedition IS NOT NULL AND date_reception IS NULL)
        OR (statut = 'RECEPTIONNE' AND date_expedition IS NOT NULL AND date_reception IS NOT NULL)
    ),
    CONSTRAINT ck_transferts_chronologie CHECK (
        (date_expedition IS NULL OR date_expedition >= date_demande)
        AND (date_reception IS NULL OR date_reception >= date_expedition)
    )
);

-- Les transferts terminés restent consultables sans bloquer le prochain départ.
CREATE UNIQUE INDEX uk_transferts_actif ON catalogue.transferts (exemplaire_id)
    WHERE statut IN ('DEMANDE','EXPEDIE');
