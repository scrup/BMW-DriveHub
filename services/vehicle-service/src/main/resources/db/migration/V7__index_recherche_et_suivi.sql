CREATE INDEX ix_modeles_categorie ON catalogue.modeles_vehicules (categorie_id);
-- Recherche par préfixe avec lower(nom) LIKE 'bmw%'.
CREATE INDEX ix_modeles_nom ON catalogue.modeles_vehicules (lower(nom) text_pattern_ops);
CREATE INDEX ix_modeles_prix ON catalogue.modeles_vehicules (prix_base, id) WHERE actif;
CREATE INDEX ix_modeles_annee ON catalogue.modeles_vehicules (annee_modele DESC, id) WHERE actif;
CREATE INDEX ix_modeles_carburant_puissance ON catalogue.modeles_vehicules (carburant, puissance) WHERE actif;

CREATE INDEX ix_exemplaires_modele_statut ON catalogue.exemplaires_vehicules (modele_id, statut, concession_id);
CREATE INDEX ix_exemplaires_concession ON catalogue.exemplaires_vehicules (concession_id);
CREATE INDEX ix_stocks_concession ON catalogue.stocks (concession_id);
CREATE INDEX ix_stocks_alerte ON catalogue.stocks (concession_id, modele_id)
    WHERE quantite_disponible <= seuil_alerte;

CREATE INDEX ix_transferts_exemplaire ON catalogue.transferts (exemplaire_id, date_demande DESC);
CREATE INDEX ix_transferts_origine ON catalogue.transferts (origine_id, date_demande DESC);
CREATE INDEX ix_transferts_destination ON catalogue.transferts (destination_id, date_demande DESC);
