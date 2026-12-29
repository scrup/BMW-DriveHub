package com.bmw.catalogue.config;

import java.util.LinkedHashMap;
import java.util.Map;

final class CatalogueOperations {
    record Doc(String tag, String example, String status, String title, String description, String conflict) {}

    private final Map<String, Doc> docs = new LinkedHashMap<>();
    private String tag;
    private String example;

    private void group(String tag, String example) {
        this.tag = tag;
        this.example = example;
    }

    private void route(String route, String title, String description) {
        route(route, title, description, null);
    }

    private void route(String route, String title, String description, String conflict) {
        String status = route.startsWith("DELETE ") ? "204" : route.startsWith("POST ")
                && !route.endsWith("/compare") && !route.endsWith("/synchronize")
                && !route.contains("/transfers/{id}/") ? "201" : "200";
        docs.put(route, new Doc(tag, example, status, title, description, conflict));
    }

    Doc find(String route) {
        return docs.get(route);
    }

    CatalogueOperations() {
        group("Véhicules", "vehicle");
        String search = "Une fiche par modèle actif avec caractéristiques complètes et exemplaire éligible. "
                + "Les filtres se cumulent. Un exemplaire disponible est prioritaire. "
                + "La quantité correspond à sa concession. Les véhicules en transfert, livrés ou retirés sont exclus.";
        String invalid = "Fiche incompatible (INVALID_VEHICLE_DATA).";
        route("GET /vehicles", "Lister les fiches du catalogue", search, invalid);
        route("GET /vehicles/search", "Rechercher des véhicules", search, invalid);
        route("GET /vehicles/{id}", "Consulter une fiche véhicule",
                "Utiliser l’UUID du modèle. Une fiche inactive ou incomplète est introuvable.", invalid);
        String compare = "Sélectionner deux ou trois modèles distincts. La réponse suit l’ordre de sélection. "
                + "Une fiche absente invalide toute la comparaison.";
        route("GET /vehicles/compare", "Comparer des fiches par identifiants", compare, invalid);
        route("POST /vehicles/compare", "Comparer des fiches par sélection JSON", compare, invalid);
        route("POST /vehicles", "Créer une fiche véhicule",
                "Crée le modèle, ses caractéristiques et un exemplaire. La catégorie et la concession doivent exister. "
                + "Le stock réel est calculé à partir des VIN disponibles.",
                "VIN déjà utilisé ou catégorie ou concession ambiguë.");
        route("PUT /vehicles/{id}", "Modifier une fiche véhicule",
                "Mise à jour partielle avec au moins un champ. Fournir les spécifications complètes si présentes. "
                + "Pour modifier un exemplaire parmi plusieurs, indiquer son VIN. Un changement de concession exige un transfert.",
                "VIN en double, exemplaire ambigu, transfert requis ou transition interdite.");
        route("PATCH /vehicles/{id}/availability", "Changer la disponibilité",
                "Le modèle doit identifier un seul exemplaire modifiable. Le stock est recalculé.",
                "Transition interdite ou exemplaire ambigu.");
        route("PATCH /vehicles/{id}/stock", "Vérifier le stock disponible",
                "Indiquer le nombre attendu. Le service recompte les exemplaires disponibles sans créer de VIN.",
                "Quantité différente du stock physique (STOCK_QUANTITY_MISMATCH) ou exemplaire ambigu.");
        route("DELETE /vehicles/{id}", "Retirer une fiche du catalogue",
                "Désactive le modèle tout en conservant ses exemplaires et son historique.");

        group("Catégories", "category");
        route("GET /categories", "Lister les catégories", "Retourne les catégories par nom par défaut.");
        route("GET /categories/{id}", "Consulter une catégorie", "Retourne le nom et la description.");
        route("POST /categories", "Créer une catégorie", "Le nom doit être unique.", "Nom déjà utilisé.");
        route("PUT /categories/{id}", "Modifier une catégorie", "Remplace le nom et la description.", "Nom déjà utilisé.");
        route("DELETE /categories/{id}", "Supprimer une catégorie", "La catégorie doit être libre de tout modèle.",
                "Catégorie associée à un modèle, même désactivé.");

        group("Concessions", "dealer");
        route("GET /dealerships", "Lister les concessions", "Filtre facultatif sur la ville.");
        route("GET /dealerships/{id}", "Consulter une concession", "Retourne les coordonnées du point de vente.");
        route("POST /dealerships", "Créer une concession", "Enregistre le nom, l’adresse, la ville et le téléphone.");
        route("PUT /dealerships/{id}", "Modifier une concession", "Remplace toutes les coordonnées.");
        route("DELETE /dealerships/{id}", "Supprimer une concession", "Seules les concessions sans référence peuvent être supprimées.",
                "Concession liée à un stock, un exemplaire ou un transfert.");

        group("Modèles", "model");
        route("GET /models", "Lister les modèles", "Sans filtre, inclut aussi les modèles désactivés et sans stock.");
        route("GET /models/active", "Lister les modèles actifs", "Inclut les modèles actifs sans exemplaire.");
        route("GET /models/active/{id}", "Consulter un modèle actif", "Un modèle désactivé renvoie une erreur 404.");
        route("GET /models/{id}", "Consulter un modèle", "Inclut la catégorie et les images, même si le modèle est inactif.");
        route("POST /models", "Créer un modèle", "Associe le modèle à une catégorie existante sans créer d’exemplaire.");
        route("PUT /models/{id}", "Remplacer un modèle", "Remplace les données et la galerie sans modifier l’activation.");
        route("PATCH /models/{id}/activation", "Activer ou désactiver un modèle", "Indiquer true pour réactiver le modèle.");
        route("DELETE /models/{id}", "Désactiver un modèle", "Conserve les caractéristiques et les exemplaires.");
        route("POST /models/compare", "Comparer les caractéristiques techniques",
                "Retourne deux ou trois modèles actifs distincts et leurs caractéristiques dans l’ordre demandé, même sans stock.");

        group("Caractéristiques", "feature");
        String numeric = "Les valeurs torqueNm et topSpeedKmh doivent être des entiers positifs sans unité.";
        route("GET /models/{modelId}/characteristics", "Lister les caractéristiques du modèle",
                "Les caractéristiques appartiennent au modèle sélectionné.");
        route("GET /characteristics/{id}", "Consulter une caractéristique", "Inclut l’identifiant du modèle propriétaire.");
        route("POST /models/{modelId}/characteristics", "Ajouter une caractéristique", numeric, "Nom déjà utilisé pour ce modèle.");
        route("PUT /characteristics/{id}", "Modifier une caractéristique", numeric, "Nom déjà utilisé pour ce modèle.");
        route("DELETE /characteristics/{id}", "Supprimer une caractéristique",
                "La suppression d’une spécification requise peut masquer la fiche véhicule.");

        group("Exemplaires", "instance");
        route("GET /instances", "Lister les exemplaires", "Retourne les véhicules physiques triés par VIN par défaut.");
        route("GET /instances/{id}", "Consulter un exemplaire", "Utiliser l’UUID de l’exemplaire physique.");
        route("GET /instances/vin/{vin}", "Rechercher un exemplaire par VIN", "Le VIN est normalisé en majuscules.");
        route("GET /models/{modelId}/instances", "Lister les exemplaires d’un modèle", "Filtre facultatif sur le statut physique.");
        route("POST /instances", "Enregistrer un exemplaire", "Crée un exemplaire disponible et synchronise son stock.", "VIN déjà utilisé.");
        route("PUT /instances/{id}", "Modifier un exemplaire", "Remplace le VIN, la couleur et le kilométrage.",
                "VIN déjà utilisé ou transfert en cours.");
        route("PATCH /instances/{id}/status", "Changer le statut physique",
                "Un véhicule disponible peut être réservé, vendu, placé en maintenance ou retiré. "
                + "Un véhicule réservé peut être libéré ou vendu. La maintenance peut se terminer par un retour ou un retrait. "
                + "Seul un véhicule vendu peut être livré. Les transferts utilisent leurs propres opérations.",
                "Transition interdite ou réservation sur modèle inactif.");

        group("Stocks", "stock");
        route("GET /stocks", "Lister les stocks", "Une ligne par couple modèle et concession.");
        route("GET /stocks/{id}", "Consulter un stock", "Inclut la quantité disponible et le seuil d’alerte.");
        route("GET /models/{modelId}/stocks", "Consulter les stocks d’un modèle", "Détail par concession.");
        route("GET /dealerships/{dealershipId}/stocks", "Consulter le stock d’une concession", "Détail par modèle.");
        route("GET /stocks/low", "Détecter les stocks faibles", "La quantité disponible est inférieure ou égale au seuil.");
        route("PATCH /stocks/{id}/threshold", "Définir le seuil d’alerte", "Le seuil est un entier positif ou nul.");
        route("POST /models/{modelId}/dealerships/{dealershipId}/stocks/synchronize", "Recalculer un stock",
                "Compte les exemplaires DISPONIBLE après verrouillage. Crée la ligne si nécessaire et conserve le seuil existant.");

        group("Transferts", "transfer");
        route("GET /transfers", "Lister les transferts", "Tri par date de demande décroissante par défaut.");
        route("GET /transfers/{id}", "Suivre un transfert", "Les dates d’expédition et de réception restent nulles avant ces opérations.");
        route("POST /transfers", "Demander un transfert", "Les deux concessions doivent être distinctes. "
                + "Le véhicule passe en transfert et quitte le stock disponible de départ.",
                "Transfert déjà ouvert, véhicule indisponible ou origine incorrecte.");
        route("POST /transfers/{id}/ship", "Expédier le véhicule", "Passe de DEMANDE à EXPEDIE et détache le véhicule de l’origine.",
                "Transfert hors de l’état DEMANDE ou exemplaire incompatible.");
        route("POST /transfers/{id}/receive", "Réceptionner le véhicule", "Passe de EXPEDIE à RECEPTIONNE et crédite le stock de destination.",
                "Transfert non expédié ou exemplaire incompatible.");
        route("POST /transfers/{id}/cancel", "Annuler la demande", "Avant expédition, rétablit la disponibilité à l’origine.",
                "Transfert déjà expédié ou clos, ou exemplaire incompatible.");
    }
}
