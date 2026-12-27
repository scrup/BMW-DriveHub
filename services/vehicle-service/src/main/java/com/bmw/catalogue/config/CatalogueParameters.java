package com.bmw.catalogue.config;

import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.models.parameters.Parameter;

import java.util.List;
import java.util.Map;

final class CatalogueParameters {
    private static final Map<String, String> SORTS = Map.of(
            "category", "name, description, id",
            "dealer", "name, address, city, phone, id",
            "model", "model, price, year, horsepower, series, active, createdAt, updatedAt, id",
            "instance", "vin, exteriorColor, mileageKm, status, id",
            "feature", "name, value, id",
            "stock", "stockQuantity, alertThreshold, updatedAt, modelId, dealershipId, id",
            "transfer", "requestedAt, shippedAt, receivedAt, status, id");

    private final JsonNode examples;

    CatalogueParameters(JsonNode examples) {
        this.examples = examples;
    }

    void describe(Parameter param, String resource) {
        String name = param.getName();
        switch (name) {
            case "id" -> set(param, resource.equals("vehicle") ? "UUID du modèle affiché." : "UUID de la ressource.",
                    id(resource));
            case "modelId" -> set(param, "UUID du modèle.", id("model"));
            case "categoryId" -> set(param, "UUID de la catégorie.", id("category"));
            case "dealershipId" -> set(param, "UUID de la concession.", id("dealer"));
            case "vin" -> set(param, "VIN de 17 caractères sans I, O ni Q.", examples.get("instance").get("vin").asText());
            case "ids" -> {
                set(param, "Deux ou trois UUID de modèles distincts. Répéter le paramètre ids.",
                        List.of(id("model"), id("model2")));
                param.setExplode(true);
                param.setStyle(Parameter.StyleEnum.FORM);
                param.getSchema().minItems(2).maxItems(3).uniqueItems(true);
            }
            case "page" -> {
                set(param, "Numéro de page à partir de 1.", 1);
                param.getSchema().setDefault(1);
            }
            case "pageSize" -> {
                set(param, "Nombre de résultats par page, de 1 à 100.", 10);
                param.getSchema().setDefault(10);
            }
            case "sort" -> {
                String fields = SORTS.get(resource);
                set(param, "Champ suivi éventuellement de ,asc ou ,desc. Champs admis — " + fields + ".",
                        fields.substring(0, fields.indexOf(',')) + ",asc");
            }
            case "city" -> set(param, "Ville exacte, sans distinction de casse.", "Tunis");
            case "active" -> set(param, "Filtrer sur l’état d’activation.", true);
            case "search" -> set(param, "Termes recherchés dans le modèle, la série, la finition ou le VIN.", "X5");
            case "minPrice" -> set(param, "Prix minimum inclus.", 40000);
            case "maxPrice" -> set(param, "Prix maximum inclus. Zéro supprime le plafond.", 100000);
            case "minPower" -> set(param, "Puissance minimale incluse en chevaux.", 200);
            case "maxPower" -> set(param, "Puissance maximale incluse en chevaux.", 500);
            case "year" -> set(param, "Année exacte du modèle.", 2025);
            case "available" -> set(param, "True pour les exemplaires disponibles, false pour les autres statuts visibles.", true);
            case "sortBy" -> set(param, "Tri du catalogue. Les modèles en vedette apparaissent en premier par défaut.",
                    "year_desc", "price_asc", "price_desc", "year_desc", "model_asc");
            case "bodyStyle" -> set(param, "Carrosserie ou ALL pour toutes.", "SUV",
                    "ALL", "SEDAN", "SUV", "COUPE", "TOURING", "GRAN_COUPE");
            case "fuelType" -> set(param, "Énergie ou ALL pour toutes.", "HYBRID",
                    "ALL", "PETROL", "DIESEL", "HYBRID", "ELECTRIC");
            case "status" -> {
                switch (resource) {
                    case "transfer" -> set(param, "État du transfert.", "DEMANDE");
                    case "instance" -> set(param, "Statut physique de l’exemplaire.", "DISPONIBLE");
                    default -> set(param, "Statut de la fiche ou ALL.", "AVAILABLE",
                            "ALL", "AVAILABLE", "RESERVED", "SOLD", "IN_MAINTENANCE");
                }
            }
        }
    }

    private String id(String resource) {
        return examples.get(resource).get("id").asText();
    }

    @SuppressWarnings("unchecked")
    private static void set(Parameter param, String description, Object example, String... choices) {
        param.setDescription(description);
        param.setExample(example);
        if (choices.length > 0) param.getSchema().setEnum(List.of(choices));
    }
}
