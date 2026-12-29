package com.bmw.catalogue.service;

import com.bmw.catalogue.dto.*;
import com.bmw.catalogue.dto.request.*;
import com.bmw.catalogue.exception.BusinessConflictException;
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
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = {
        "spring.datasource.url=${CATALOGUE_TEST_URL}",
        "spring.datasource.username=${CATALOGUE_TEST_USER}",
        "spring.datasource.password=${CATALOGUE_TEST_PASSWORD}"
})
@ActiveProfiles("dev")
@Transactional
class VehicleServiceIT {
    @Autowired VehicleService vehicles;
    @Autowired CategorieService categories;
    @Autowired ConcessionService dealers;
    @Autowired ExemplaireVehiculeService instances;
    @Autowired EntityManager em;
    private final ObjectMapper json = new ObjectMapper();
    private static final String VIN = "WBA12345678901234";
    private static final String OTHER = "WBA12345678901235";
    private UUID dealer;

    @BeforeEach
    void setup() {
        categories.create(new CategorieRequest("SUV", null));
        dealer = dealers.create(new ConcessionRequest("Tunis", "Rue BMW", "Tunis", "12345678")).id();
    }

    private CreateVehicleRequest input(String vin, VehicleStatus status) {
        return new CreateVehicleRequest(vin, "X Series", "X5", "Sport", 2025,
                new BigDecimal("80000.50"), FuelType.HYBRID, BodyStyle.SUV, status, 3, 12, "Tunis",
                true, true, "/x5.jpg", "BMW X5 Sport", new VehicleSpecifications("3.0", 300, 500,
                "6 s", 220, "Auto", "xDrive", "7 L/100 km", "Bleu", "Cuir"));
    }

    @Test
    void assemblesPersistedDataAndSoftDeletes() {
        var request = input(VIN, VehicleStatus.AVAILABLE);
        var created = vehicles.create(request);
        em.clear();
        var result = vehicles.getById(created.id());
        assertThat(result.specifications()).isEqualTo(request.specifications());
        assertThat(result.stockQuantity()).isOne();
        assertThat(result.locationCenter()).isEqualTo("Tunis");
        vehicles.remove(created.id());
        assertThatThrownBy(() -> vehicles.getById(created.id())).isInstanceOf(ResourceNotFoundException.class);
        assertThat(instances.getByVin(VIN)).isNotNull();
    }

    @Test
    void filtersAndPaginatesDistinctModels() throws Exception {
        var first = vehicles.create(input(VIN, VehicleStatus.RESERVED));
        instances.create(new CreateExemplaireRequest(first.id(), dealer, OTHER, "Noir", 0));
        vehicles.create(input("WBA12345678901236", VehicleStatus.SOLD));
        em.clear();
        var page = vehicles.list(json.readValue("""
                {"search":" x5 ","fuelType":"HYBRID","bodyStyle":"SUV","status":"ALL","year":2025,
                 "sortBy":"price_asc","minPower":300,"maxPrice":90000,"pageSize":1,"page":2}
                """, VehicleFilterRequest.class));
        assertThat(page.total()).isEqualTo(2);
        assertThat(page.items()).hasSize(1);
        assertThat(vehicles.getById(first.id()).vin()).isEqualTo(OTHER);
        var filter = new VehicleFilterRequest(null, null, null, null, null, null, null, null,
                null, null, null, dealer, null, null, true);
        assertThat(vehicles.list(filter).items()).singleElement().satisfies(v -> assertThat(v.vin()).isEqualTo(OTHER));
    }

    @Test
    void patchesFalseAndZeroAndUpdatesSpecifications() throws Exception {
        var request = input(VIN, VehicleStatus.AVAILABLE);
        var id = vehicles.create(request).id();
        var patch = json.readValue("""
                {"featured":false,"mileageKm":0,"vin":"WBA12345678901235"}
                """, UpdateVehicleRequest.class);
        var changed = vehicles.update(id, patch);
        assertThat(changed.featured()).isFalse();
        assertThat(changed.mileageKm()).isZero();
        assertThat(changed.vin()).isEqualTo(OTHER);
        assertThat(changed.specifications()).isEqualTo(request.specifications());
        var full = json.readValue(json.writeValueAsString(request).replace("500", "550"), UpdateVehicleRequest.class);
        vehicles.update(id, full);
        em.clear();
        assertThat(vehicles.getById(id).specifications().torqueNm()).isEqualTo(550);
    }

    @Test
    void reconcilesStockAndRejectsArtificialQuantities() {
        var id = vehicles.create(input(VIN, VehicleStatus.RESERVED)).id();
        assertThat(vehicles.updateStock(id, new UpdateStockRequest(0)).stockQuantity()).isZero();
        assertThat(vehicles.updateAvailability(id, new UpdateAvailabilityRequest(VehicleStatus.AVAILABLE))
                .stockQuantity()).isOne();
        assertThatThrownBy(() -> vehicles.updateStock(id, new UpdateStockRequest(3)))
                .isInstanceOf(BusinessConflictException.class);
    }

    @Test
    void requiresExplicitVinForMultipleInstances() throws Exception {
        var id = vehicles.create(input(VIN, VehicleStatus.AVAILABLE)).id();
        instances.create(new CreateExemplaireRequest(id, dealer, OTHER, "Noir", 0));
        var patch = json.readValue("""
                {"vin":"WBA12345678901235","status":"RESERVED"}
                """, UpdateVehicleRequest.class);
        assertThat(vehicles.update(id, patch).stockQuantity()).isOne();
        assertThat(vehicles.getById(id).vin()).isEqualTo(VIN);
        assertThatThrownBy(() -> vehicles.updateAvailability(id, new UpdateAvailabilityRequest(VehicleStatus.SOLD)))
                .isInstanceOf(BusinessConflictException.class);
    }

    @Test
    void preventsDirectRelocation() throws Exception {
        var id = vehicles.create(input(VIN, VehicleStatus.AVAILABLE)).id();
        dealers.create(new ConcessionRequest("Sfax", "Avenue BMW", "Sfax", "22222222"));
        var patch = json.readValue("{\"locationCenter\":\"Sfax\"}", UpdateVehicleRequest.class);
        assertThatThrownBy(() -> vehicles.update(id, patch)).isInstanceOf(BusinessConflictException.class);
    }

    @Test
    void validatesNestedRequests() {
        assertThatThrownBy(() -> vehicles.create(input("bad", VehicleStatus.AVAILABLE)))
                .isInstanceOf(ConstraintViolationException.class);
    }
}
