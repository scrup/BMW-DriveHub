package com.bmw.catalogue.controller;

import com.bmw.catalogue.dto.BodyStyle;
import com.bmw.catalogue.dto.FuelType;
import com.bmw.catalogue.dto.VehicleSpecifications;
import com.bmw.catalogue.dto.VehicleStatus;
import com.bmw.catalogue.dto.request.CategorieRequest;
import com.bmw.catalogue.dto.request.ConcessionRequest;
import com.bmw.catalogue.dto.request.CreateVehicleRequest;
import com.bmw.catalogue.dto.response.ApiErrorResponse;
import com.bmw.catalogue.dto.response.VehicleResponse;
import com.bmw.catalogue.entity.Categorie;
import com.bmw.catalogue.entity.Concession;
import com.bmw.catalogue.service.CategorieService;
import com.bmw.catalogue.service.ConcessionService;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "server.address=127.0.0.1",
        "spring.datasource.url=${CATALOGUE_TEST_URL}",
        "spring.datasource.username=${CATALOGUE_TEST_USER}",
        "spring.datasource.password=${CATALOGUE_TEST_PASSWORD}"
})
@ActiveProfiles("dev")
class CatalogueHttpIT {
    private static final String API = "/api/v1/";
    private static final String VEHICLES = API + "vehicles";
    @Autowired TestRestTemplate http;
    @Autowired CategorieService categories;
    @Autowired ConcessionService dealers;
    @Autowired TransactionTemplate transactions;
    @Autowired EntityManager em;
    @MockBean JwtDecoder jwtDecoder;
    private UUID category;
    private UUID dealer;

    @BeforeEach
    void authenticateAdminWrites() {
        Jwt admin = Jwt.withTokenValue("catalogue-it-token")
                .header("alg", "none")
                .issuer("http://localhost:8081/realms/car-platform")
                .subject("catalogue-it-admin")
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .claim("aud", List.of("car-platform-vehicle-service"))
                .claim("realm_access", Map.of("roles", List.of("ADMIN")))
                .build();
        when(jwtDecoder.decode("catalogue-it-token")).thenReturn(admin);
        List<ClientHttpRequestInterceptor> interceptors = http.getRestTemplate().getInterceptors();
        interceptors.add((request, body, execution) -> {
            if (!HttpMethod.GET.matches(request.getMethod().name())) {
                request.getHeaders().setBearerAuth("catalogue-it-token");
            }
            return execution.execute(request, body);
        });
        http.getRestTemplate().setInterceptors(interceptors);
    }

    @ParameterizedTest
    @ValueSource(strings = {"categories", "dealerships", "models", "characteristics",
            "instances", "stocks", "transfers", "vehicles"})
    void missingResourceHasReactErrorContract(String resource) {
        var response = http.getForEntity(API + resource + "/" + UUID.randomUUID(), ApiErrorResponse.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        var error = response.getBody();
        assertThat(error).isNotNull();
        assertThat(error.status()).isEqualTo(404);
        assertThat(error.code()).isEqualTo("NOT_FOUND");
        assertThat(error.message()).isNotBlank();
        assertThat(error.details()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"categories", "dealerships", "models", "instances", "stocks",
            "transfers", "vehicles", "models/{id}/characteristics"})
    void rejectsInvalidPageBeforeLookup(String resource) {
        var response = http.getForEntity(API + resource + "?page=0", ApiErrorResponse.class, UUID.randomUUID());
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().details()).containsKey("page");
    }

    private CreateVehicleRequest fixture(VehicleStatus status) {
        category = categories.create(new CategorieRequest("SUV", null)).id();
        String name = "Centre " + UUID.randomUUID();
        dealer = dealers.create(new ConcessionRequest(name, "Rue BMW", "Tunis", "12345678")).id();
        return new CreateVehicleRequest("WBA12345678901237", "X Series", "X5", "Sport", 2025,
                BigDecimal.valueOf(80000), FuelType.HYBRID, BodyStyle.SUV, status, 1, 0, name,
                false, true, "/x5.jpg", "BMW X5 Sport", new VehicleSpecifications(
                "3.0", 300, 500, "6 s", 220, "Auto", "xDrive", "7 L/100 km", "Bleu", "Cuir"));
    }

    @Test
    void duplicateVinRollsBackModelAndSpecificationsAcrossRequests() {
        var payload = fixture(VehicleStatus.AVAILABLE);
        var created = http.postForEntity(VEHICLES, payload, VehicleResponse.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        var id = created.getBody().id();
        assertThat(created.getHeaders().getLocation().getPath()).isEqualTo(VEHICLES + "/" + id);

        var duplicate = http.postForEntity(VEHICLES, payload, ApiErrorResponse.class);
        assertThat(duplicate.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(duplicate.getBody().code()).isEqualTo("VIN_ALREADY_EXISTS");
        assertThat(duplicate.getBody().details()).containsKey("vin");
        assertThat(http.getForObject(VEHICLES + "/" + id, VehicleResponse.class).stockQuantity()).isOne();
        transactions.executeWithoutResult(tx -> {
            assertThat(em.createQuery("select count(m) from ModeleVehicule m where m.categorie.id = :id", Long.class)
                    .setParameter("id", category).getSingleResult()).isOne();
            assertThat(em.createQuery("select count(c) from Caracteristique c where c.modele.categorie.id = :id", Long.class)
                    .setParameter("id", category).getSingleResult()).isEqualTo(7L);
        });
    }

    @Test
    void rejectedStatusChangeRollsBackPriceAndMileage() {
        var payload = fixture(VehicleStatus.SOLD);
        var created = http.postForObject(VEHICLES, payload, VehicleResponse.class);
        String url = VEHICLES + "/" + created.id();
        var changes = Map.of("status", "AVAILABLE", "price", 1, "mileageKm", 999);
        var error = http.exchange(url, HttpMethod.PUT, new HttpEntity<>(changes), ApiErrorResponse.class);
        assertThat(error.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(error.getBody().code()).isEqualTo("INVALID_STATUS_TRANSITION");
        var stored = http.getForObject(url, VehicleResponse.class);
        assertThat(stored.price()).isEqualByComparingTo(payload.price());
        assertThat(stored.mileageKm()).isZero();
        assertThat(stored.status()).isEqualTo(VehicleStatus.SOLD);
        assertThat(stored.stockQuantity()).isZero();
    }

    @Test
    void filtersCommittedDataAndReadsStockThroughDealership() {
        var payload = fixture(VehicleStatus.AVAILABLE);
        var created = http.postForObject(VEHICLES, payload, VehicleResponse.class);
        var page = http.getForObject(VEHICLES + "?categoryId={category}&dealershipId={dealer}&available=true"
                + "&sortBy=price_desc&page=1&pageSize=6", JsonNode.class, category, dealer);
        assertThat(page.get("total").asInt()).isOne();
        assertThat(page.at("/items/0/id").asText()).isEqualTo(created.id().toString());
        assertThat(page.at("/items/0/specifications/torqueNm").asInt()).isEqualTo(500);
        var stocks = http.getForObject(API + "dealerships/{dealer}/stocks", JsonNode.class, dealer);
        assertThat(stocks.at("/items/0/stockQuantity").asInt()).isOne();
    }

    // Les requêtes HTTP ont leur propre transaction. Nettoyage limité à la catégorie créée par ce test.
    @AfterEach
    void cleanup() {
        if (category == null) return;
        transactions.executeWithoutResult(tx -> {
            for (String entity : new String[]{"Stock", "ExemplaireVehicule", "Caracteristique"}) {
                em.createQuery("delete from " + entity + " e where e.modele.id in "
                        + "(select m.id from ModeleVehicule m where m.categorie.id = :id)")
                        .setParameter("id", category).executeUpdate();
            }
            em.createQuery("delete from ModeleVehicule m where m.categorie.id = :id")
                    .setParameter("id", category).executeUpdate();
            em.remove(em.find(Categorie.class, category));
            if (dealer != null) em.remove(em.find(Concession.class, dealer));
        });
    }
}
