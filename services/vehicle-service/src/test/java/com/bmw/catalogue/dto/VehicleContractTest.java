package com.bmw.catalogue.dto;

import com.bmw.catalogue.dto.request.*;
import com.bmw.catalogue.dto.response.PaginatedResponse;
import com.bmw.catalogue.dto.response.StockResponse;
import com.bmw.catalogue.dto.response.VehicleResponse;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.json.JsonTest;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@JsonTest
class VehicleContractTest {
    private static final ValidatorFactory FACTORY = Validation.buildDefaultValidatorFactory();
    private final Validator validator = FACTORY.getValidator();

    @Autowired
    private ObjectMapper json;

    private static final String PAYLOAD = """
            {
              "vin":" wba12345678901234 ", "series":"X Series", "model":"X5", "trim":"Sport",
              "year":2025, "price":80000.50, "fuelType":"HYBRID", "bodyStyle":"SUV",
              "status":"AVAILABLE", "stockQuantity":3, "mileageKm":0, "locationCenter":"Tunis",
              "featured":false, "isNewArrival":true, "imageUrl":"/images/x5.jpg",
              "description":"Exemple de véhicule",
              "specifications":{
                "engine":"3.0", "horsepower":300, "torqueNm":500, "acceleration0To100":"6 s",
                "topSpeedKmh":220, "transmission":"Auto", "drivetrain":"xDrive",
                "rangeOrConsumption":"7 L/100 km", "exteriorColor":"Bleu", "interiorTrim":"Cuir"
              }
            }
            """;

    @AfterAll
    static void closeValidator() {
        FACTORY.close();
    }

    @Test
    void acceptsReactFormAndNormalizesVin() throws Exception {
        var form = json.readValue(PAYLOAD, CreateVehicleRequest.class);
        assertThat(validator.validate(form)).isEmpty();
        assertThat(form.vin()).isEqualTo("WBA12345678901234");
        assertThat(form.isNewArrival()).isTrue();
        assertThat(form.featured()).isFalse();
        assertThat(form.fuelType()).isEqualTo(FuelType.HYBRID);
        assertThat(validator.validate(json.readValue(PAYLOAD, UpdateVehicleRequest.class))).isEmpty();
    }

    @Test
    void returnsReactVehicleAndOneBasedPage() throws Exception {
        var expected = (com.fasterxml.jackson.databind.node.ObjectNode) json.readTree(PAYLOAD);
        expected.put("id", UUID.randomUUID().toString());
        expected.putArray("galleryUrls").add("/images/side.jpg");
        expected.put("createdAt", "2026-01-01T00:00:00Z");
        expected.put("updatedAt", "2026-01-01T00:00:00Z");
        var vehicle = json.treeToValue(expected, VehicleResponse.class);
        var page = PaginatedResponse.from(new PageImpl<>(List.of(vehicle), PageRequest.of(1, 6), 7));
        var output = json.readTree(json.writeValueAsBytes(page));
        assertThat(output.size()).isEqualTo(5);
        assertThat(output.path("items").get(0)).isEqualTo(expected);
        assertThat(output.path("page").asInt()).isEqualTo(2);
        assertThat(output.path("pageSize").asInt()).isEqualTo(6);
        assertThat(output.path("total").asInt()).isEqualTo(7);
        assertThat(output.path("totalPages").asInt()).isEqualTo(2);
    }

    @Test
    void rejectsBadVinAndInvalidNestedSpecification() throws Exception {
        var input = PAYLOAD.replace("wba12345678901234", "WBI12345678901234")
                .replace("300,", "0,");
        var invalid = json.readValue(input, CreateVehicleRequest.class);
        assertThat(validator.validate(invalid)).extracting(v -> v.getPropertyPath().toString())
                .contains("vin", "specifications.horsepower");
    }

    @Test
    void partialUpdatePreservesFalseAndRejectsEmptyBody() throws Exception {
        var change = json.readValue("{\"featured\":false}", UpdateVehicleRequest.class);
        assertThat(validator.validate(change)).isEmpty();
        assertThat(change.featured()).isFalse();
        assertThat(change.isNewArrival()).isNull();
        assertThat(validator.validate(json.readValue("{}", UpdateVehicleRequest.class))).isNotEmpty();
    }

    @Test
    void rejectsFractionalStockAndNumericEnums() {
        assertThatThrownBy(() -> json.readValue("{\"stockQuantity\":1.5}", UpdateStockRequest.class))
                .isInstanceOf(JsonMappingException.class);
        assertThatThrownBy(() -> json.readValue("{\"status\":0}", UpdateAvailabilityRequest.class))
                .isInstanceOf(JsonMappingException.class);
    }

    @Test
    void acceptsAllAndChecksBounds() throws Exception {
        var filter = json.readValue("""
                {"fuelType":"ALL","status":"ALL","bodyStyle":"ALL","sortBy":"year_desc"}
                """, VehicleFilterRequest.class);
        assertThat(validator.validate(filter)).isEmpty();
        assertThat(filter.page()).isOne();
        assertThat(filter.pageSize()).isEqualTo(10);
        var invalid = json.readValue("""
                {"minPrice":20,"maxPrice":5,"minPower":10,"maxPower":1,"page":0,"sortBy":"invalid"}
                """, VehicleFilterRequest.class);
        assertThat(validator.validate(invalid)).hasSize(4);
    }

    @Test
    void validatesComparisonAndRoute() {
        var a = UUID.randomUUID();
        var b = UUID.randomUUID();
        assertThat(validator.validate(new CompareVehiclesRequest(List.of(a,b)))).isEmpty();
        assertThat(validator.validate(new CompareVehiclesRequest(List.of(a)))).isNotEmpty();
        assertThat(validator.validate(new CompareVehiclesRequest(List.of(a,a)))).isNotEmpty();
        assertThat(validator.validate(new CreateTransfertRequest(b,a,a))).isNotEmpty();
        assertThat(validator.validate(new UpdateStockThresholdRequest(-1))).isNotEmpty();
    }

    @Test
    void stockAtThresholdIsLow() {
        var stock = new StockResponse(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                3, 3, Instant.EPOCH);
        assertThat(json.valueToTree(stock).path("lowStock").asBoolean()).isTrue();
    }
}
