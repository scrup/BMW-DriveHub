CREATE TABLE catalogue.caracteristiques (
    id uuid PRIMARY KEY,
    modele_id uuid NOT NULL REFERENCES catalogue.modeles_vehicules(id),
    nom varchar(100) NOT NULL CHECK (nom ~ '[^[:space:]]'),
    valeur varchar(255) NOT NULL CHECK (valeur ~ '[^[:space:]]'),
    CONSTRAINT uk_caracteristiques UNIQUE (modele_id, nom)
);
