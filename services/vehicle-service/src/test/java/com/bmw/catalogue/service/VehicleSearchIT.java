package com.bmw.catalogue.service;

import com.bmw.catalogue.dto.*;
import com.bmw.catalogue.dto.request.*;
import com.bmw.catalogue.dto.response.VehicleResponse;
import com.bmw.catalogue.exception.ResourceNotFoundException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = {
        "spring.datasource.url=${CATALOGUE_TEST_URL}",
        "spring.datasource.username=${CATALOGUE_TEST_USER}",
        "spring.datasource.password=${CATALOGUE_TEST_PASSWORD}"
})
@ActiveProfiles("dev")
@Transactional
class VehicleSearchIT {
    @Autowired VehicleService vehicles;
    @Autowired CategorieService categories;
    @Autowired ConcessionService dealers;
    @Autowired ModeleVehiculeService models;
    @Autowired EntityManager em;
    private final ObjectMapper json = new ObjectMapper();
    private UUID x5, x3, x1, category, dealer;

    private UUID create(int n, int price, int year, VehicleStatus status) {
        return vehicles.create(new CreateVehicleRequest("WBA1234567890123" + n, "X Series", "X" + n,
                "M Sport", year, BigDecimal.valueOf(price), FuelType.HYBRID, BodyStyle.SUV, status, 1,
                0, "Tunis", n == 3, false, "/car.jpg", "BMW véhicule", new VehicleSpecifications(
                "3.0", 100 * n, 500, "6 s", 220, "Auto", "xDrive", "7 L/100 km", "Bleu", "Cuir"))).id();
    }

    @BeforeEach
    void setup() {
        category = categories.create(new CategorieRequest("SUV", null)).id();
        dealer = dealers.create(new ConcessionRequest("Tunis", "Rue BMW", "Tunis", "12345678")).id();
        x5 = create(5, 90000, 2024, VehicleStatus.AVAILABLE);
        x3 = create(3, 40000, 2023, VehicleStatus.RESERVED);
        x1 = create(1, 50000, 2025, VehicleStatus.AVAILABLE);
        em.clear();
    }

    private VehicleFilterRequest filter(String input) throws Exception {
        return json.readValue(input, VehicleFilterRequest.class);
    }

    @Test
    void searchesAcrossFieldsIgnoringCaseAndAcceptsLiteralWildcards() throws Exception {
        var query = filter("""
                {"search":"  sport  X5 series 01235 ","fuelType":"ALL","status":"ALL","bodyStyle":"ALL"}
                """);
        assertThat(vehicles.list(query).items()).extracting(VehicleResponse::id).containsExactly(x5);
        assertThat(vehicles.search(filter("{\"search\":\"%_\"}")).total()).isZero();
    }

    @Test
    void intersectsInclusiveFilters() throws Exception {
        var query = filter("""
                {"categoryId":"%s","dealershipId":"%s","fuelType":"HYBRID","year":2023,
                 "minPrice":40000,"maxPrice":40000,"minPower":300,"maxPower":300,
                 "status":"RESERVED","available":false,"bodyStyle":"SUV"}
                """.formatted(category, dealer));
        assertThat(vehicles.search(query).items()).extracting(VehicleResponse::id).containsExactly(x3);
        assertThat(vehicles.search(filter("""
                {"available":true,"status":"RESERVED"}
                """)).total()).isZero();
        assertThat(vehicles.search(filter("""
                {"available":true,"maxPrice":0}
                """)).total()).isEqualTo(2);
    }

    @Test
    void respectsAllReactSortModes() throws Exception {
        assertThat(vehicles.list(filter("{}")).items().getFirst().id()).isEqualTo(x3);
        assertOrder("price_asc", x3, x1, x5);
        assertOrder("price_desc", x5, x1, x3);
        assertOrder("year_desc", x1, x5, x3);
        assertOrder("model_asc", x1, x3, x5);
    }

    private void assertOrder(String sort, UUID... expected) throws Exception {
        var query = filter("{\"sortBy\":\"" + sort + "\"}");
        assertThat(vehicles.search(query).items()).extracting(VehicleResponse::id).containsExactly(expected);
    }

    @Test
    void paginatesTiesWithoutDuplicatesAndKeepsTotalPastEnd() throws Exception {
        var extra = create(4, 40000, 2023, VehicleStatus.AVAILABLE);
        String page = """
                {"page":%d,"pageSize":1,"sortBy":"price_asc"}
                """;
        var first = vehicles.list(filter(page.formatted(1)));
        var second = vehicles.list(filter(page.formatted(2)));
        assertThat(List.of(first.items().getFirst().id(), second.items().getFirst().id()))
                .containsExactlyInAnyOrder(extra, x3);
        var last = vehicles.list(filter(page.formatted(5)));
        assertThat(last.items()).isEmpty();
        assertThat(last.total()).isEqualTo(4);
        assertThat(last.totalPages()).isEqualTo(4);
    }

    @Test
    void rejectsInvalidSearchInputs() throws Exception {
        for (String input : List.of("{\"page\":0}", "{\"pageSize\":101}", "{\"sortBy\":\"unknown\"}",
                "{\"minPower\":300,\"maxPower\":50}", "{\"minPrice\":5,\"maxPrice\":2}")) {
            var query = filter(input);
            assertThatThrownBy(() -> vehicles.search(query)).isInstanceOf(ConstraintViolationException.class);
        }
    }

    @Test
    void comparesInSelectionOrderWithSpecifications() {
        var request = new CompareVehiclesRequest(List.of(x1, x5, x3));
        var result = vehicles.compare(request);
        assertThat(result).extracting(VehicleResponse::id).containsExactly(x1, x5, x3);
        assertThat(result).extracting(v -> v.specifications().horsepower()).containsExactly(100, 500, 300);
        assertThat(result.getLast().stockQuantity()).isZero();
    }

    @Test
    void technicalComparisonIncludesModelsWithoutStock() {
        var id = models.create(new ModeleVehiculeRequest(category, "X7", "3.0", FuelType.HYBRID, 300,
                BigDecimal.valueOf(95000), 2025, "Description", "X", "Sport", "/main",
                List.of("a", "b"), true, false)).id();
        em.clear();
        var request = new CompareVehiclesRequest(List.of(id, x5));
        var result = vehicles.compareModels(request);
        assertThat(result.getFirst().model().galleryUrls()).containsExactly("a", "b");
        assertThat(result.getLast().characteristics()).hasSize(7);
        assertThatThrownBy(() -> vehicles.compare(request)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void rejectsDuplicateOrInvalidSelectionSizes() {
        for (var ids : List.of(List.of(x1), List.of(x1, x1), List.of(x1, x3, x5, UUID.randomUUID()))) {
            assertThatThrownBy(() -> vehicles.compare(new CompareVehiclesRequest(ids)))
                    .isInstanceOf(ConstraintViolationException.class);
        }
    }

    @Test
    void neverReturnsPartialComparison() {
        vehicles.remove(x5);
        var request = new CompareVehiclesRequest(List.of(x1, x5));
        assertThatThrownBy(() -> vehicles.compare(request)).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> vehicles.compareModels(request)).isInstanceOf(ResourceNotFoundException.class);
    }
}
