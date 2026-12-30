package com.bmw.gateway;

import com.nimbusds.jose.*;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.*;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.*;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"eureka.client.enabled=false", "spring.cloud.loadbalancer.retry.enabled=false"})
class DriveHubGatewayTest {
    private static HttpServer stub;
    private static RSAKey key;
    @Autowired WebTestClient client;

    @DynamicPropertySource
    static void setup(DynamicPropertyRegistry properties) throws Exception {
        key = new RSAKeyGenerator(2048).keyID("test").generate();
        stub = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        stub.createContext("/", exchange -> {
            var headers = exchange.getRequestHeaders();
            boolean directory = exchange.getRequestURI().getPath().startsWith("/api/admin/users");
            boolean leaked = directory != headers.containsKey("Authorization") || headers.containsKey("Cookie")
                    || headers.containsKey("X-Authenticated-Role") || headers.containsKey("X-Internal-Auth-Secret");
            String body = exchange.getRequestURI().getPath().equals("/keys")
                    ? new JWKSet(key.toPublicJWK()).toString() : "{}";
            if (exchange.getRequestURI().getPath().equals("/v3/api-docs")) {
                body = """
                    {"openapi":"3.1.0","servers":[{"url":"http://private"}],
                     "paths":{"/api/maintenance":{"get":{}},"/api/v1/vehicles":{"get":{},"post":{}},
                              "/api/admin/users":{"get":{"servers":[{"url":"http://private"}]}}}}
                    """;
            }
            String path=exchange.getRequestURI().getPath();
            if (path.equals("/v3/api-docs")) {
                body=body.replace("\"paths\":{","\"paths\":{\"/api/offers\":{\"get\":{}},\"/api/v1/reservations-orders\":{\"post\":{}},");
            } else if(path.equals("/api-docs/swagger-ui-init.js")){
                body="var options={\"swaggerDoc\":{\"openapi\":\"3.0.0\",\"paths\":{\"/api/v1/reclamations\":{\"get\":{}}}}};";
            } else if(path.startsWith("/api/maintenance")){
                String expected=path.endsWith("/start")?"TECHNICIEN":path.endsWith("/my-requests")?"CUSTOMER":"ADMIN";
                leaked=headers.containsKey("Authorization") || headers.containsKey("Cookie")
                    || !"test-maintenance".equals(headers.getFirst("X-Internal-Auth-Secret"))
                    || !"test".equals(headers.getFirst("X-Authenticated-Client-Id"))
                    || !expected.equals(headers.getFirst("X-Authenticated-Role"));
            } else if(path.startsWith("/api/v1/reservations-orders") || path.startsWith("/api/v1/reclamations") || path.equals("/api/offers")){
                String slug=path.contains("reservations")?"reservation":path.contains("reclamations")?"reclamation":"fidelity";
                leaked=headers.containsKey("Authorization") || headers.containsKey("Cookie")
                    || !("test-"+slug).equals(headers.getFirst("X-Internal-Auth-Secret"))
                    || !"test".equals(headers.getFirst("X-Authenticated-Client-Id"))
                    || !"ADMIN".equals(headers.getFirst("X-Authenticated-Role"));
            }
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type","application/json");
            exchange.getResponseHeaders().set("Access-Control-Allow-Origin","http://localhost:3000");
            exchange.sendResponseHeaders(leaked ? 400 : 200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        stub.start();
        for (var service : TeamRoutes.ALL) {
            String prefix="drivehub.peers."+service.slug();
            properties.add(prefix+".host", () -> "127.0.0.1");
            properties.add(prefix+".port", () -> stub.getAddress().getPort());
            properties.add(prefix+".secret", () -> "test-"+service.slug());
            properties.add("spring.cloud.discovery.client.simple.instances."+service.id()+"[0].uri",
                () -> "http://127.0.0.1:"+stub.getAddress().getPort());
        }
        properties.add("drivehub.directory-port", () -> stub.getAddress().getPort());
        String url = "http://127.0.0.1:" + stub.getAddress().getPort();
        properties.add("spring.cloud.discovery.client.simple.instances.user-management-service[0].uri", () -> url);
        properties.add("spring.security.oauth2.resourceserver.jwt.jwk-set-uri", () -> url + "/keys");
        properties.add("spring.cloud.discovery.client.simple.instances.vehicle-catalogue-service[0].uri", () -> url);
    }

    @AfterAll static void stop() { if (stub != null) stub.stop(0); }

    String token(String role, String audience) throws Exception {
        var claims = new JWTClaimsSet.Builder().issuer("http://localhost:8081/realms/car-platform")
            .audience(audience).subject("test").issueTime(new Date())
            .expirationTime(new Date(System.currentTimeMillis() + 60000))
            .claim("realm_access", Map.of("roles", List.of(role))).build();
        var jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID("test").build(), claims);
        jwt.sign(new RSASSASigner(key));
        return jwt.serialize();
    }

    @Test void directoryUsesDiscoveredPortAndForwardsOnlyVerifiedBearer() throws Exception {
        client.get().uri("/api/admin/users?max=1")
            .header("Authorization","Bearer " + token("ADMIN","car-platform-gateway"))
            .header("X-Authenticated-Role","ADMIN").cookie("session","test")
            .exchange().expectStatus().isOk().expectHeader().valueEquals("X-DriveHub-Route","directory-eureka");
        client.get().uri("/api/admin/users")
            .header("Authorization","Bearer " + token("CUSTOMER","car-platform-gateway"))
            .exchange().expectStatus().isForbidden();
        client.get().uri("/health/user-management").exchange().expectStatus().isOk()
            .expectHeader().valueEquals("X-DriveHub-Route","directory-eureka");
    }

    @Test void swaggerDiscoversBothServicesWithoutPassingBearer() throws Exception {
        client.get().uri("/swagger-ui/index.html").exchange().expectStatus().isOk();
        client.get().uri("/v3/api-docs/swagger-config").exchange().expectStatus().isOk()
            .expectBody().jsonPath("$.urls.length()").isEqualTo(6);
        for (String name : List.of("vehicle-catalogue","user-management")) {
            client.get().uri("/v3/api-docs/" + name)
                .header("Authorization","Bearer " + token("ADMIN","car-platform-gateway"))
                .exchange().expectStatus().isOk().expectBody()
                .jsonPath("$.servers[0].url").isEqualTo("/")
                .jsonPath("$.components.securitySchemes.bearerAuth.scheme").isEqualTo("bearer")
                .jsonPath("$.paths['/api/v1/vehicles'].get.security").isEmpty()
                .jsonPath("$.paths['/api/v1/vehicles'].post.security[0].bearerAuth").isArray()
                .jsonPath("$.paths['/api/admin/users'].get.servers").doesNotExist()
                .jsonPath("$.paths['/api/admin/users'].get.responses['403']").exists();
        }
    }

    @Test void onlyDocumentSupportedOperations() {
        var claims=TeamRoutes.ALL.stream().filter(s->s.slug().equals("reclamation")).findFirst().orElseThrow();
        Assertions.assertFalse(claims.allows("/api/v1/reclamations/stream","GET"));
        Assertions.assertTrue(claims.allows("/api/v1/reclamations/id","GET"));
        Assertions.assertFalse(claims.allows("/api/v1/reclamations/id","DELETE"));
    }

    @Test void teamRoutes() throws Exception {
        var paths=Map.of("maintenance","/api/maintenance","fidelity","/api/offers","reservation","/api/v1/reservations-orders","reclamation","/api/v1/reclamations");
        String admin=token("ADMIN","car-platform-gateway");
        for(var entry:paths.entrySet()){
            client.get().uri("/v3/api-docs/"+entry.getKey()).headers(h->h.setBearerAuth(admin))
                .exchange().expectStatus().isOk().expectBody().jsonPath("$.paths.length()").isEqualTo(1)
                .jsonPath("$.servers[0].url").isEqualTo("/");
            client.get().uri(entry.getValue()).headers(h->h.setBearerAuth(admin))
                .header("X-Internal-Auth-Secret","spoof").header("X-Authenticated-Role","CUSTOMER")
                .exchange().expectStatus().isOk().expectHeader().valueEquals("X-DriveHub-Route",entry.getKey()+"-eureka");
        }
        for(String path:List.of("/api/v1/reservations-orders/analytics","/api/users/other/coupons","/api/v1/reservations-orders?userId=other")){
            client.get().uri(path).header("Authorization","Bearer "+token("CUSTOMER","car-platform-gateway"))
                .exchange().expectStatus().isForbidden();
        }
    }

    @Test void workshopRoles() throws Exception {
        String root="/api/maintenance";
        String customer=token("CUSTOMER","car-platform-gateway");
        String tech=token("TECHNICIEN","car-platform-gateway");
        client.get().uri(root+"/my-requests").headers(h->h.setBearerAuth(customer))
            .exchange().expectStatus().isOk().expectHeader().valueEquals("X-DriveHub-Route","maintenance-eureka");
        client.patch().uri(root+"/123/start").headers(h->h.setBearerAuth(tech))
            .header("X-Authenticated-Role","ADMIN").exchange().expectStatus().isOk();
        client.get().uri(root).headers(h->h.setBearerAuth(customer)).exchange().expectStatus().isForbidden();
        client.patch().uri(root+"/123/assign").headers(h->h.setBearerAuth(tech)).exchange().expectStatus().isForbidden();
        client.patch().uri(root+"/123/start").headers(h->h.setBearerAuth(customer)).exchange().expectStatus().isForbidden();
        client.get().uri(root+"/123/unknown").headers(h->h.setBearerAuth(tech)).exchange().expectStatus().isNotFound();
    }

    @Test void publicCatalogueUsesDiscovery() {
        client.get().uri("/api/v1/vehicles?page=1").header("Origin","http://localhost:3000")
            .exchange().expectStatus().isOk()
            .expectHeader().valueEquals("Access-Control-Allow-Origin","http://localhost:3000")
            .expectHeader().valueEquals("X-DriveHub-Route","catalogue-eureka");
    }
    @Test void anonymousRequestsAreRejected() {
        for (String path : List.of("/api/admin/users", "/api/admin/supervision", "/api/v1/stocks",
                "/api/maintenance", "/api/v1/reservations-orders", "/api/loyalty/tiers")) {
            client.get().uri(path).exchange().expectStatus().isUnauthorized();
        }
        client.post().uri("/api/v1/vehicles").exchange().expectStatus().isUnauthorized();
    }
    @Test void wrongAudienceIsRejected() throws Exception {
        client.get().uri("/api/v1/stocks").header("Authorization","Bearer " + token("ADMIN","other"))
            .exchange().expectStatus().isUnauthorized();
    }
    @Test void customerIsForbidden() throws Exception {
        client.get().uri("/api/v1/stocks").header("Authorization","Bearer " + token("CUSTOMER","car-platform-gateway"))
            .exchange().expectStatus().isForbidden();
    }
    @Test void adminCanReadWithoutLeakingIdentityToCatalogue() throws Exception {
        client.get().uri("/api/v1/stocks").header("Authorization","Bearer " + token("ADMIN","car-platform-gateway"))
            .header("X-Authenticated-Role","ADMIN").header("X-Internal-Auth-Secret","test")
            .cookie("session","test").exchange().expectStatus().isOk();
    }
    @Test void disallowOtherOrigins() {
        client.get().uri("/api/v1/vehicles").header("Origin","https://other.example")
            .exchange().expectStatus().isForbidden();
    }
    @Test void preflightIsAllowedForReact() {
        client.options().uri("/api/admin/users").header("Origin","http://localhost:3000")
            .header("Access-Control-Request-Method","GET").header("Access-Control-Request-Headers","authorization")
            .exchange().expectStatus().is2xxSuccessful()
            .expectHeader().valueEquals("Access-Control-Allow-Origin","http://localhost:3000");
    }
}
