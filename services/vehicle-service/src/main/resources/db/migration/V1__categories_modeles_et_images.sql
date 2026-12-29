CREATE TABLE catalogue.categories (
    id uuid PRIMARY KEY,
    nom varchar(100) NOT NULL CHECK (nom ~ '[^[:space:]]'),
    description text,
    CONSTRAINT uk_categories_nom UNIQUE (nom)
);

CREATE TABLE catalogue.modeles_vehicules (
    id uuid PRIMARY KEY,
    categorie_id uuid NOT NULL REFERENCES catalogue.categories(id),
    nom varchar(150) NOT NULL CHECK (nom ~ '[^[:space:]]'),
    motorisation varchar(150) NOT NULL CHECK (motorisation ~ '[^[:space:]]'),
    carburant varchar(30) NOT NULL CHECK (carburant IN ('ESSENCE','DIESEL','HYBRIDE','ELECTRIQUE')),
    puissance integer NOT NULL CHECK (puissance > 0),
    prix_base numeric(15,2) NOT NULL CHECK (prix_base > 0 AND prix_base <> 'NaN'::numeric),
    annee_modele integer NOT NULL CHECK (annee_modele > 0),
    description text,
    actif boolean NOT NULL DEFAULT true,
    serie varchar(100),
    finition varchar(150),
    image_url text,
    en_vedette boolean NOT NULL DEFAULT false,
    nouveaute boolean NOT NULL DEFAULT false,
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE catalogue.modele_images (
    modele_id uuid NOT NULL REFERENCES catalogue.modeles_vehicules(id) ON DELETE CASCADE,
    position_image integer NOT NULL CHECK (position_image >= 0),
    url text NOT NULL CHECK (url ~ '[^[:space:]]'),
    PRIMARY KEY (modele_id, position_image)
);
