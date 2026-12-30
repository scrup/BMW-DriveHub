package com.bmw.catalogue.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=${CATALOGUE_TEST_URL}",
        "spring.datasource.username=${CATALOGUE_TEST_USER}",
        "spring.datasource.password=${CATALOGUE_TEST_PASSWORD}"
})
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Transactional
class CatalogueRestIT {
    private static final String API = "/api/v1";
    private static final String VIN = "WBA12345678901234";
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    private JsonNode send(MockHttpServletRequestBuilder request, Object body, int code) throws Exception {
        request.with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")));
        if (body != null) request.contentType(APPLICATION_JSON).content(json.writeValueAsBytes(body));
        var response = mvc.perform(request).andExpect(status().is(code)).andReturn().getResponse();
        if (code == 204) assertThat(response.getContentAsByteArray()).isEmpty();
        var result = json.readTree(response.getContentAsByteArray());
        if (code == 201) assertThat(response.getHeader("Location")).endsWith("/" + result.get("id").asText());
        if (code >= 400) {
            assertThat(result.path("status").asInt()).isEqualTo(code);
            assertThat(result.path("message").asText()).isNotBlank();
            assertThat(result.path("code").asText()).isNotBlank();
        }
        return result;
    }

    private String create(String path, Object body) throws Exception {
        return send(post(API + path), body, 201).get("id").asText();
    }

    private JsonNode read(String path) throws Exception {
        return send(get(API + path), null, 200);
    }

    private Map<String, String> dealer(String name) {
        return Map.of("name", name, "address", "Rue BMW", "city", name, "phone", "12345678");
    }

    private JsonNode vehicle(String vin) throws Exception {
        return json.readTree("""
                {"vin":"%s","series":"X Series","model":"X5","trim":"Sport","year":2025,
                 "price":80000.50,"fuelType":"HYBRID","bodyStyle":"SUV","status":"AVAILABLE",
                 "stockQuantity":3,"mileageKm":0,"locationCenter":"Tunis","featured":false,
                 "isNewArrival":true,"imageUrl":"/images/x5.jpg","description":"BMW X5 Sport",
                 "specifications":{"engine":"3.0","horsepower":300,"torqueNm":500,
                 "acceleration0To100":"6 s","topSpeedKmh":220,"transmission":"Auto",
                 "drivetrain":"xDrive","rangeOrConsumption":"7 L/100 km","exteriorColor":"Bleu",
                 "interiorTrim":"Cuir"}}
                """.formatted(vin));
    }

    @Test
    void reactVehicleLifecycle() throws Exception {
        create("/categories", Map.of("name", "SUV"));
        create("/dealerships", dealer("Tunis"));
        String id = create("/vehicles", vehicle(VIN));
        String path = "/vehicles/" + id;
        assertThat(read(path).path("isNewArrival").asBoolean()).isTrue();
        var page = read("/vehicles?search=x5&fuelType=ALL&status=AVAILABLE&sortBy=year_desc&page=1&pageSize=6");
        assertThat(page.path("items").get(0).path("id").asText()).isEqualTo(id);
        assertThat(page.path("pageSize").asInt()).isEqualTo(6);
        assertThat(read("/vehicles/search?minPower=300").path("total").asInt()).isOne();
        assertThat(send(put(API + path), Map.of("featured", true), 200).get("featured").asBoolean()).isTrue();
        var reserved = send(patch(API + path + "/availability"), Map.of("status", "RESERVED"), 200);
        assertThat(reserved.get("stockQuantity").asInt()).isZero();
        send(patch(API + path + "/stock"), Map.of("stockQuantity", 0), 200);
        send(delete(API + path), null, 204);
        send(get(API + path), null, 404);
    }

    @Test
    void comparesReactAndTechnicalData() throws Exception {
        create("/categories", Map.of("name", "SUV"));
        create("/dealerships", dealer("Tunis"));
        String a = create("/vehicles", vehicle(VIN));
        String b = create("/vehicles", vehicle("WBA12345678901235"));
        var selection = Map.of("ids", List.of(b, a));
        var rows = send(post(API + "/vehicles/compare"), selection, 200);
        assertThat(rows.get(0).get("id").asText()).isEqualTo(b);
        assertThat(read("/vehicles/compare?ids=" + a + "," + b).size()).isEqualTo(2);
        var models = send(post(API + "/models/compare"), selection, 200);
        assertThat(models.get(0).get("characteristics").size()).isEqualTo(7);
    }

    @Test
    void managesReferences() throws Exception {
        String category = "/categories/" + create("/categories", Map.of("name", "SUV"));
        String center = "/dealerships/" + create("/dealerships", dealer("Tunis"));
        read(category);
        read(center);
        read("/categories?sort=name,desc&pageSize=2");
        read("/dealerships?city=Tunis");
        send(put(API + category), Map.of("name", "Sedan"), 200);
        send(put(API + center), dealer("Sfax"), 200);
        send(delete(API + category), null, 204);
        send(delete(API + center), null, 204);
    }

    @Test
    void managesModelsAndFeatures() throws Exception {
        String category = create("/categories", Map.of("name", "SUV"));
        var model = Map.of("categoryId", category, "model", "X5", "engine", "3.0", "fuelType", "HYBRID",
                "horsepower", 300, "price", 80000, "year", 2025, "featured", true, "isNewArrival", true);
        String id = create("/models", model);
        String path = "/models/" + id;
        read(path);
        read("/models?active=true");
        read("/models/active");
        read("/models/active/" + id);
        send(put(API + path), model, 200);
        String feature = "/characteristics/" + create(path + "/characteristics", Map.of("name", "Test", "value", "A"));
        read(path + "/characteristics");
        read(feature);
        send(put(API + feature), Map.of("name", "Test", "value", "B"), 200);
        send(delete(API + feature), null, 204);
        send(delete(API + path), null, 204);
        send(patch(API + path + "/activation"), Map.of("active", true), 200);
    }

    @Test
    void handlesInventoryAndTransfers() throws Exception {
        create("/categories", Map.of("name", "SUV"));
        String origin = create("/dealerships", dealer("Tunis"));
        String target = create("/dealerships", dealer("Sfax"));
        String model = create("/vehicles", vehicle(VIN));
        String other = "WBA12345678901235";
        String id = create("/instances", Map.of("modelId", model, "dealershipId", origin,
                "vin", other, "exteriorColor", "Noir", "mileageKm", 0));
        String path = "/instances/" + id;
        read("/instances");
        read(path);
        read("/instances/vin/" + other);
        read("/models/" + model + "/instances?status=DISPONIBLE");
        send(put(API + path), Map.of("vin", other, "exteriorColor", "Bleu", "mileageKm", 5), 200);
        send(patch(API + path + "/status"), Map.of("status", "RESERVE"), 200);
        send(patch(API + path + "/status"), Map.of("status", "DISPONIBLE"), 200);
        var stock = read("/models/" + model + "/stocks").get("items").get(0);
        String stockPath = "/stocks/" + stock.get("id").asText();
        read("/stocks");
        read(stockPath);
        send(patch(API + stockPath + "/threshold"), Map.of("alertThreshold", 3), 200);
        read("/stocks/low");
        send(post(API + "/models/" + model + "/dealerships/" + origin + "/stocks/synchronize"), null, 200);
        var route = Map.of("instanceId", id, "originId", origin, "destinationId", target);
        String cancelled = create("/transfers", route);
        send(post(API + "/transfers/" + cancelled + "/cancel"), null, 200);
        String transfer = "/transfers/" + create("/transfers", route);
        read(transfer);
        read("/transfers?status=DEMANDE");
        send(post(API + transfer + "/ship"), null, 200);
        send(post(API + transfer + "/receive"), null, 200);
        var destination = read("/dealerships/" + target + "/stocks");
        assertThat(destination.get("items").get(0).get("stockQuantity").asInt()).isOne();
    }

    @Test
    void rejectsInvalidInputs() throws Exception {
        var error = send(post(API + "/vehicles"), Map.of("vin", "bad"), 400);
        assertThat(error.path("details").has("vin")).isTrue();
        send(get(API + "/vehicles?pageSize=101"), null, 400);
        send(get(API + "/vehicles?year=invalid"), null, 400);
        send(get(API + "/vehicles/not-a-uuid"), null, 400);
        send(get(API + "/categories?page=0"), null, 400);
        send(get(API + "/vehicles/compare?ids=" + UUID.randomUUID()), null, 400);
        send(post(API + "/vehicles/compare"), Map.of("ids", List.of()), 400);
        send(patch(API + "/vehicles/" + UUID.randomUUID() + "/availability"), Map.of("status", "BAD"), 400);
    }

    @Test
    void reportsConflict() throws Exception {
        create("/categories", Map.of("name", "SUV"));
        var error = send(post(API + "/categories"), Map.of("name", "SUV"), 409);
        assertThat(error.get("code").asText()).isEqualTo("CATEGORY_NAME_EXISTS");
    }

    @Test
    void acceptsReactDevPreflight() throws Exception {
        mvc.perform(options(API + "/vehicles").header("Origin", "http://localhost:3000")
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "authorization,content-type"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:3000"));
    }
}
