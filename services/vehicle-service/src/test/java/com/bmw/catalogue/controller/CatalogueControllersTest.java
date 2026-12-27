package com.bmw.catalogue.controller;

import com.bmw.catalogue.dto.VehicleStatus;
import com.bmw.catalogue.dto.request.*;
import com.bmw.catalogue.exception.CatalogueRestAdvice;
import com.bmw.catalogue.service.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.UUID;

import static com.bmw.catalogue.enums.StatutTransfert.EXPEDIE;
import static com.bmw.catalogue.enums.StatutVehicule.RESERVE;
import static org.mockito.Mockito.*;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(MockitoExtension.class)
class CatalogueControllersTest {
    private static final String API = "/api/v1";
    private final UUID id = UUID.randomUUID();
    @Mock CategorieService categories;
    @Mock ConcessionService dealers;
    @Mock ModeleVehiculeService models;
    @Mock CaracteristiqueService features;
    @Mock ExemplaireVehiculeService instances;
    @Mock StockService stocks;
    @Mock TransfertService transfers;
    @Mock VehicleService vehicles;
    private MockMvc mvc;

    @BeforeEach
    void setup() {
        mvc = MockMvcBuilders.standaloneSetup(
                new CategorieController(categories), new ConcessionController(dealers),
                new ModeleVehiculeController(models), new CaracteristiqueController(features),
                new ExemplaireVehiculeController(instances), new StockController(stocks),
                new TransfertController(transfers), new VehicleController(vehicles))
                .setControllerAdvice(new CatalogueRestAdvice()).build();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/categories", "/dealerships", "/models", "/models/{id}/characteristics",
            "/instances", "/transfers", "/vehicles", "/vehicles/compare", "/models/compare"})
    void rejectsIncompleteCreationOrComparisonBeforeCallingService(String path) throws Exception {
        mvc.perform(post(API + path, id).contentType(APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.details").isNotEmpty());
        verifyNoInteractions(categories, dealers, models, features, instances, transfers, vehicles, stocks);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/stocks/{id}/threshold", "/vehicles/{id}/stock", "/vehicles/{id}/availability",
            "/models/{id}/activation", "/instances/{id}/status"})
    void refusesEmptyPatch(String path) throws Exception {
        mvc.perform(patch(API + path, id).contentType(APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.details").isNotEmpty());
        verifyNoInteractions(stocks, vehicles, models, instances);
    }

    @Test
    void deletesCategoryWithoutResponseBody() throws Exception {
        mvc.perform(delete(API + "/categories/{id}", id))
                .andExpect(status().isNoContent()).andExpect(content().string(""));
        verify(categories).delete(id);
    }

    @Test
    void bindsCityAndDescendingSort() throws Exception {
        mvc.perform(get(API + "/dealerships?city=Sfax&page=3&pageSize=25&sort=name,desc"))
                .andExpect(status().isOk());
        verify(dealers).list("Sfax", 3, 25, Sort.by("name").descending());
    }

    @Test
    void distinguishesInactiveFromAllModels() throws Exception {
        mvc.perform(get(API + "/models?active=false")).andExpect(status().isOk());
        verify(models).list(false, 1, 10, Sort.unsorted());
    }

    @Test
    void passesFeatureNameAndValueToUpdate() throws Exception {
        mvc.perform(put(API + "/characteristics/{id}", id).contentType(APPLICATION_JSON)
                .content("{\"name\":\"torqueNm\",\"value\":\"410\"}")).andExpect(status().isOk());
        verify(features).update(id, new CaracteristiqueRequest("torqueNm", "410"));
    }

    @Test
    void appliesModelAndStatusTogether() throws Exception {
        mvc.perform(get(API + "/models/{id}/instances?status=RESERVE", id)).andExpect(status().isOk());
        verify(instances).listByModel(id, RESERVE, 1, 10, Sort.unsorted());
    }

    @Test
    void passesZeroThresholdUnchanged() throws Exception {
        mvc.perform(patch(API + "/stocks/{id}/threshold", id).contentType(APPLICATION_JSON)
                .content("{\"alertThreshold\":0}")).andExpect(status().isOk());
        verify(stocks).updateThreshold(id, new UpdateStockThresholdRequest(0));
    }

    @Test
    void filtersTransfersAndDispatchesReceipt() throws Exception {
        mvc.perform(get(API + "/transfers?status=EXPEDIE")).andExpect(status().isOk());
        mvc.perform(post(API + "/transfers/{id}/receive", id)).andExpect(status().isOk());
        verify(transfers).list(EXPEDIE, 1, 10, Sort.unsorted());
        verify(transfers).receive(id);
        verifyNoMoreInteractions(transfers);
    }

    @Test
    void bindsReactAvailability() throws Exception {
        mvc.perform(patch(API + "/vehicles/{id}/availability", id).contentType(APPLICATION_JSON)
                .content("{\"status\":\"IN_MAINTENANCE\"}")).andExpect(status().isOk());
        verify(vehicles).updateAvailability(id, new UpdateAvailabilityRequest(VehicleStatus.IN_MAINTENANCE));
    }
}
