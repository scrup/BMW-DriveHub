package com.bmw.gateway;

import com.fasterxml.jackson.databind.node.ObjectNode;
import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

@RestController
class GatewayDocs {
    private static final Set<String> PUBLIC_READS = Set.of(
        "/api/v1/vehicles", "/api/v1/vehicles/search", "/api/v1/vehicles/compare",
        "/api/v1/vehicles/{id}", "/api/v1/categories", "/api/v1/dealerships",
        "/api/v1/models/{modelId}/stocks");
    private static final Set<String> METHODS = Set.of("get", "post", "put", "patch", "delete");

    @GetMapping("/swagger-ui.html")
    ResponseEntity<Void> ui() {
        return ResponseEntity.status(302).location(URI.create("/swagger-ui/index.html")).build();
    }

    @GetMapping("/v3/api-docs/swagger-config")
    Map<String, Object> config() {
        return Map.of("urls", List.of(
            Map.of("name","Vehicle Catalogue", "url","/v3/api-docs/vehicle-catalogue"),
            Map.of("name","User Management", "url","/v3/api-docs/user-management"),
            Map.of("name","Fidelity & Campaigns", "url","/v3/api-docs/fidelity"),
            Map.of("name","Reservations & Orders", "url","/v3/api-docs/reservation"),
            Map.of("name","Maintenance", "url","/v3/api-docs/maintenance"),
            Map.of("name","Reclamations", "url","/v3/api-docs/reclamation")));
    }

    static Mono<ObjectNode> rewrite(ServerWebExchange exchange, ObjectNode doc) {
        if (doc == null) return Mono.empty();
        if (!doc.has("openapi") || !(doc.get("paths") instanceof ObjectNode paths)) return Mono.just(doc);
        doc.putArray("servers").addObject().put("url", "/").put("description","BMW DriveHub Gateway");
        var schemas = doc.withObject("/components").withObject("/securitySchemes");
        schemas.removeAll();
        schemas.putObject("bearerAuth").put("type","http").put("scheme","bearer")
            .put("bearerFormat","JWT").put("description","Jeton d’accès Keycloak du realm car-platform. Saisir le JWT seul.");
        doc.remove("security");
        if (paths.has("/api/admin/users")) {
            doc.withObject("/info").put("title","BMW · User Management")
                .put("description","Gestion des comptes Keycloak. Toutes les opérations nécessitent le rôle ADMIN.");
        }
        paths.properties().forEach(entry -> {
            if (!(entry.getValue() instanceof ObjectNode item)) return;
            item.remove("servers");
            for (String method : METHODS) {
                if (!(item.get(method) instanceof ObjectNode op)) continue;
                op.remove("servers");
                boolean isPublic = ("get".equals(method) && PUBLIC_READS.contains(entry.getKey()))
                    || ("post".equals(method) && "/api/v1/vehicles/compare".equals(entry.getKey()));
                var security = op.putArray("security");
                var responses = op.withObject("/responses");
                if (!isPublic) {
                    security.addObject().putArray("bearerAuth");
                    response(responses,"401","Jeton absent, expiré ou invalide");
                    response(responses,"403","Accès refusé pour ce rôle ou cette ressource");
                }
                response(responses,"503","Service indisponible ou absent du registre");
                if (entry.getKey().startsWith("/api/admin/users")) {
                    response(responses,"400","Paramètres ou données invalides");
                    response(responses,"502","Échec de la requête vers Keycloak");
                }
            }
        });
        return Mono.just(doc);
    }

    private static void response(ObjectNode responses, String code, String description) {
        if (!responses.has(code)) responses.putObject(code).put("description", description);
    }
}
