CREATE TABLE catalogue.concessions (
    id uuid PRIMARY KEY,
    nom varchar(150) NOT NULL CHECK (nom ~ '[^[:space:]]'),
    adresse varchar(255) NOT NULL CHECK (adresse ~ '[^[:space:]]'),
    ville varchar(100) NOT NULL CHECK (ville ~ '[^[:space:]]'),
    telephone varchar(30) NOT NULL CHECK (telephone ~ '[^[:space:]]')
);
