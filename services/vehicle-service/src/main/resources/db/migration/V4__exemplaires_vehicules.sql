CREATE TABLE catalogue.exemplaires_vehicules (
    id uuid PRIMARY KEY,
    modele_id uuid NOT NULL REFERENCES catalogue.modeles_vehicules(id),
    concession_id uuid REFERENCES catalogue.concessions(id),
    vin varchar(17) NOT NULL,
    couleur varchar(100) NOT NULL CHECK (couleur ~ '[^[:space:]]'),
    kilometrage integer NOT NULL CHECK (kilometrage >= 0),
    statut varchar(30) NOT NULL DEFAULT 'DISPONIBLE',
    version bigint NOT NULL DEFAULT 0 CHECK (version >= 0),
    CONSTRAINT uk_exemplaires_vin UNIQUE (vin),
    CONSTRAINT ck_exemplaires_vin CHECK (vin COLLATE "C" ~ '^[A-HJ-NPR-Z0-9]{17}$'),
    CONSTRAINT ck_exemplaires_statut CHECK (statut IN (
        'DISPONIBLE','RESERVE','VENDU','LIVRE','RETIRE','EN_MAINTENANCE','EN_TRANSFERT'
    )),
    CONSTRAINT ck_exemplaires_localisation CHECK (concession_id IS NOT NULL OR statut = 'EN_TRANSFERT')
);
