package com.bmw.catalogue.config;

import com.bmw.catalogue.dto.response.ApiErrorResponse;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.headers.Header;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

@Configuration(proxyBeanMethods = false)
@Profile("!bootstrap")
public class CatalogueOpenApiConfig {
    private static final String JSON = "application/json";
    private final CatalogueOperations operations = new CatalogueOperations();
    private final JsonNode examples;
    private final CatalogueParameters parameters;

    public CatalogueOpenApiConfig(ObjectMapper mapper) throws IOException {
        try (var stream = new ClassPathResource("openapi/examples.json").getInputStream()) {
            examples = mapper.readTree(stream);
        }
        parameters = new CatalogueParameters(examples);
    }

    @Bean
    OpenApiCustomizer catalogueDocumentation() {
        return this::document;
    }

    private void document(OpenAPI api) {
        api.setInfo(new Info().title("BMW · Catalogue de véhicules").version("v1")
                .description("API du catalogue BMW pour le Front Office et le Back Office. "
                        + "Les exemples utilisent des données fictives. Remplacez les UUID par ceux de votre environnement. "
                        + "Les opérations d’écriture modifient réellement les données. "
                        + "Les pages commencent à 1 et les dates sont au format ISO 8601."));
        ModelConverters.getInstance(true).read(ApiErrorResponse.class).forEach(api::schema);
        describeSchemas(api);
        api.getPaths().forEach((path, item) -> item.readOperationsMap().forEach((method, operation) -> {
            String route = method.name() + " " + path.substring("/api/v1".length());
            var doc = operations.find(route);
            if (doc == null) return;
            operation.setTags(List.of(doc.tag()));
            operation.setSummary(doc.title());
            operation.setDescription(doc.description());
            if (operation.getParameters() != null) {
                operation.getParameters().forEach(p -> parameters.describe(p, doc.example()));
            }
            if (operation.getRequestBody() != null) {
                var body = operation.getRequestBody();
                body.setDescription(doc.description());
                var media = body.getContent().get(JSON);
                String ref = media.getSchema().get$ref();
                media.setExample(examples.get(ref.substring(ref.lastIndexOf('/') + 1)));
            }
            responses(operation, route, doc);
        }));
    }

    private void describeSchemas(OpenAPI api) {
        var schemas = api.getComponents().getSchemas();
        schemas.get("UpdateVehicleRequest").setMinProperties(1);
        schemas.get("ApiErrorResponse").setRequired(List.of("status", "code", "message", "details"));
        schemas.forEach((name, schema) -> {
            if (schema.getProperties() == null) return;
            Map<String, Schema> properties = schema.getProperties();
            properties.forEach((key, field) -> {
                switch (key) {
                    case "vin" -> field.setDescription("Identifiant unique du véhicule physique, 17 caractères sans I, O ni Q.");
                    case "modelId" -> field.setDescription("UUID du modèle du catalogue.");
                    case "categoryId" -> field.setDescription("UUID de la catégorie existante.");
                    case "dealershipId" -> field.setDescription("UUID de la concession.");
                    case "originId" -> field.setDescription("UUID de la concession de départ de l’exemplaire.");
                    case "destinationId" -> field.setDescription("UUID d’une concession différente de celle du départ.");
                    case "instanceId" -> field.setDescription("UUID de l’exemplaire physique.");
                    case "locationCenter" -> field.setDescription("Nom de la concession. Le nom doit identifier une seule concession.");
                    case "ids" -> field.uniqueItems(true).description("UUID de deux ou trois modèles distincts, dans l’ordre voulu.");
                    case "mileageKm" -> field.setDescription("Kilométrage en kilomètres.");
                    case "horsepower" -> field.setDescription("Puissance en chevaux.");
                    case "torqueNm" -> field.setDescription("Couple moteur en newtons-mètres.");
                    case "topSpeedKmh" -> field.setDescription("Vitesse maximale en km/h.");
                    case "lowStock" -> field.setDescription("Vrai lorsque la quantité disponible ne dépasse pas le seuil.");
                    case "stockQuantity" -> field.setDescription(name.equals("CreateVehicleRequest") || name.equals("UpdateVehicleRequest")
                            ? "Valeur du formulaire. La quantité effective est déterminée par les exemplaires disponibles."
                            : "Nombre d’exemplaires disponibles dans la concession pour le modèle.");
                    case "details" -> field.setDescription("Messages par champ. Une erreur générale peut utiliser la clé _global.");
                }
            });
        });
        nullable(api, "TransfertResponse", "shippedAt", "receivedAt");
        nullable(api, "ExemplaireResponse", "dealershipId");
        nullable(api, "CategorieResponse", "description");
        nullable(api, "ModeleVehiculeResponse", "description", "series", "trim", "imageUrl");
    }

    private void nullable(OpenAPI api, String name, String... keys) {
        Schema<?> schema = api.getComponents().getSchemas().get(name);
        for (String key : keys) {
            schema.getProperties().get(key).setTypes(new LinkedHashSet<>(List.of("string", "null")));
        }
    }

    private void responses(Operation op, String route, CatalogueOperations.Doc doc) {
        var success = op.getResponses().getOrDefault(doc.status(), op.getResponses().get("200"));
        if (success == null) success = new ApiResponse();
        var responses = new ApiResponses().addApiResponse(doc.status(), success);
        op.setResponses(responses);
        if ("204".equals(doc.status())) {
            success.setDescription("Opération terminée. Aucun corps de réponse.");
            success.setContent(null);
        } else {
            boolean paged = op.getParameters() != null && op.getParameters().stream()
                    .anyMatch(p -> "page".equals(p.getName()));
            boolean created = "201".equals(doc.status());
            success.setDescription(created ? "Ressource créée." : paged
                    ? "Page de résultats avec total, numéro, taille et nombre de pages." : doc.title() + ".");
            if (created) {
                success.addHeaderObject("Location", new Header().description("Chemin de la nouvelle ressource.")
                        .schema(new StringSchema().format("uri-reference")));
            }
            success.getContent().get(JSON).setExample(result(route, doc.example(), paged));
        }
        if (op.getRequestBody() != null || op.getParameters() != null && !op.getParameters().isEmpty()) {
            error(responses, 400, "BAD_REQUEST", "Paramètre ou corps invalide. Les contraintes de validation produisent VALIDATION_ERROR avec les messages par champ.");
        }
        if (route.contains("{") || route.endsWith("/compare") || route.equals("POST /vehicles")
                || route.equals("POST /instances") || route.equals("POST /models") || route.equals("POST /transfers")) {
            error(responses, 404, "NOT_FOUND", "Ressource demandée ou référence introuvable.");
        }
        error(responses, 405, "METHOD_NOT_ALLOWED", "Méthode HTTP non autorisée.");
        error(responses, 406, "NOT_ACCEPTABLE", "Format de réponse indisponible.");
        if (doc.conflict() != null || (!route.startsWith("GET ") && !route.endsWith("/compare"))) {
            error(responses, 409, conflictCode(route), doc.conflict() == null
                    ? "Modification concurrente ou conflit de référence." : doc.conflict());
        }
        if (op.getRequestBody() != null) {
            error(responses, 415, "UNSUPPORTED_MEDIA_TYPE", "Envoyer un corps application/json.");
        }
        error(responses, 500, "INTERNAL_SERVER_ERROR", "Une erreur interne est survenue.");
        error(responses, 503, "SERVICE_UNAVAILABLE", "Catalogue temporairement indisponible.");
    }

    private String conflictCode(String route) {
        if (route.startsWith("GET ") || route.equals("POST /vehicles/compare")) return "INVALID_VEHICLE_DATA";
        if (route.endsWith("/stock")) return "STOCK_QUANTITY_MISMATCH";
        if (route.endsWith("/availability") || route.endsWith("/status")) return "INVALID_STATUS_TRANSITION";
        if (route.equals("POST /transfers")) return "TRANSFER_IN_PROGRESS";
        if (route.startsWith("POST /transfers/")) return "INVALID_TRANSFER_STATUS";
        if (route.startsWith("DELETE /categories")) return "CATEGORY_IN_USE";
        if (route.startsWith("DELETE /dealerships")) return "DEALERSHIP_IN_USE";
        if (route.contains("/categories")) return "CATEGORY_NAME_EXISTS";
        if (route.contains("/characteristics") && !route.startsWith("DELETE")) return "CHARACTERISTIC_NAME_EXISTS";
        if (route.matches("(POST|PUT) /(vehicles|instances)(/\\{id})?")) return "VIN_ALREADY_EXISTS";
        return "CONCURRENT_UPDATE";
    }

    private void error(ApiResponses responses, int status, String code, String message) {
        var example = switch (code) {
            case "VIN_ALREADY_EXISTS" -> new ApiErrorResponse(409, code, "Un exemplaire possède déjà ce VIN.",
                    Map.of("vin", List.of("Un exemplaire possède déjà ce VIN.")));
            case "STOCK_QUANTITY_MISMATCH" -> new ApiErrorResponse(409, code,
                    "Le stock doit correspondre au nombre d'exemplaires disponibles.",
                    Map.of("stockQuantity", List.of("Le stock doit correspondre au nombre d'exemplaires disponibles.")));
            case "BAD_REQUEST" -> new ApiErrorResponse(400, code, "Paramètres de requête invalides.", Map.of());
            default -> new ApiErrorResponse(status, code, message, Map.of());
        };
        var media = new MediaType().schema(new Schema<>().$ref("#/components/schemas/ApiErrorResponse")).example(example);
        responses.addApiResponse(Integer.toString(status), new ApiResponse().description(message)
                .content(new Content().addMediaType(JSON, media)));
    }

    private Object result(String route, String name, boolean paged) {
        ObjectNode row = examples.get(name).deepCopy();
        if (paged) return Map.of("items", List.of(row), "page", 1, "pageSize", 10, "total", 1, "totalPages", 1);
        switch (route) {
            case "GET /vehicles/compare", "POST /vehicles/compare" -> {
                return List.of(row, examples.get("vehicle2"));
            }
            case "POST /models/compare" -> {
                return List.of(Map.of("model", row, "characteristics", List.of(examples.get("feature"))),
                        Map.of("model", examples.get("model2"), "characteristics", List.of(examples.get("feature2"))));
            }
            case "PUT /vehicles/{id}" -> row.put("price", 86500).put("featured", false);
            case "PATCH /vehicles/{id}/availability" -> row.put("status", "RESERVED").put("stockQuantity", 0);
            case "PATCH /instances/{id}/status" -> row.put("status", "RESERVE");
            case "PATCH /models/{id}/activation" -> row.put("active", false);
            case "POST /transfers/{id}/ship" -> row.put("status", "EXPEDIE").put("shippedAt", "2026-01-15T11:00:00Z");
            case "POST /transfers/{id}/receive" -> row.put("status", "RECEPTIONNE")
                    .put("shippedAt", "2026-01-15T11:00:00Z").put("receivedAt", "2026-01-16T09:00:00Z");
            case "POST /transfers/{id}/cancel" -> row.put("status", "ANNULE");
        }
        return row;
    }
}
