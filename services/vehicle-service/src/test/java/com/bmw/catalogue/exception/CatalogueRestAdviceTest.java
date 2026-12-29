package com.bmw.catalogue.exception;

import com.bmw.catalogue.controller.VehicleController;
import com.bmw.catalogue.service.VehicleService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.CannotCreateTransactionException;

import java.sql.SQLException;
import java.util.UUID;

import static org.hamcrest.Matchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.http.MediaType.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class CatalogueRestAdviceTest {
    private static final String API = "/api/v1/vehicles";
    private static final UUID ID = UUID.randomUUID();
    private final VehicleService service = mock(VehicleService.class);
    private MockMvc mvc;

    @BeforeEach
    void setup() {
        mvc = MockMvcBuilders.standaloneSetup(new VehicleController(service))
                .setControllerAdvice(new CatalogueRestAdvice()).build();
    }

    private ResultActions check(MockHttpServletRequestBuilder request, int status, String code) throws Exception {
        return mvc.perform(request.accept(APPLICATION_JSON))
                .andExpect(status().is(status))
                .andExpect(content().contentTypeCompatibleWith(APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value(status))
                .andExpect(jsonPath("$.code").value(code))
                .andExpect(jsonPath("$.message").isNotEmpty())
                .andExpect(jsonPath("$.details").isMap())
                .andExpect(content().string(not(containsString("private_db"))));
    }

    private ResultActions failure(RuntimeException ex, int status, String code) throws Exception {
        doThrow(ex).when(service).getById(ID);
        return check(get(API + "/" + ID), status, code);
    }

    @Test
    void mapsBusinessConflictsToFormFields() throws Exception {
        failure(new BusinessConflictException("VIN_ALREADY_EXISTS", "VIN déjà enregistré.",
                new SQLException("private_db")), 409, "VIN_ALREADY_EXISTS")
                .andExpect(jsonPath("$.details.vin[0]").value("VIN déjà enregistré."));
        failure(new InvalidFieldException("sort", "Tri invalide."), 400, "VALIDATION_ERROR")
                .andExpect(jsonPath("$.details.sort").isArray());
        failure(new ResourceNotFoundException("Véhicule", ID), 404, "NOT_FOUND");
    }

    @Test
    void identifiesBodyAndQueryFields() throws Exception {
        check(post(API).contentType(APPLICATION_JSON).content("""
                {"specifications":{"horsepower":-1}}
                """), 400, "VALIDATION_ERROR")
                .andExpect(jsonPath("$.details['specifications.horsepower'][0]").isString());
        check(get(API).param("minPrice", "20").param("maxPrice", "10"), 400, "VALIDATION_ERROR")
                .andExpect(jsonPath("$.details.maxPrice").isArray());
        check(get(API + "/invalid"), 400, "BAD_REQUEST").andExpect(jsonPath("$.details.id").isArray());
        check(get(API + "/compare"), 400, "BAD_REQUEST").andExpect(jsonPath("$.details.ids").isArray());
    }

    @Test
    void rejectsMalformedJsonAndUnknownEnumWithoutEchoingInput() throws Exception {
        check(post(API).contentType(APPLICATION_JSON).content("{private_db"), 400, "BAD_REQUEST");
        check(patch(API + "/" + ID + "/availability").contentType(APPLICATION_JSON)
                .content("{\"status\":\"private_db\"}"), 400, "BAD_REQUEST")
                .andExpect(jsonPath("$.details.status[0]").isString());
    }

    @Test
    void preservesHttpHeadersAndStatus() throws Exception {
        check(delete(API), 405, "METHOD_NOT_ALLOWED")
                .andExpect(header().string("Allow", containsString("GET")));
        check(post(API).contentType(TEXT_PLAIN).content("private_db"), 415, "UNSUPPORTED_MEDIA_TYPE");
    }

    @Test
    void mapsConstraintAndConcurrencyConflicts() throws Exception {
        failure(new DataIntegrityViolationException("private_db", new SQLException("private_db", "23505")),
                409, "DUPLICATE_RESOURCE");
        failure(new DataIntegrityViolationException("private_db", new SQLException("private_db", "23503")),
                409, "REFERENCE_CONFLICT");
        failure(new OptimisticLockingFailureException("private_db"), 409, "CONCURRENT_UPDATE");
    }

    @Test
    void shieldsUnexpectedAndPersistenceErrors() throws Exception {
        failure(new CannotCreateTransactionException("private_db"), 503, "SERVICE_UNAVAILABLE");
        failure(new IllegalStateException("private_db"), 500, "INTERNAL_SERVER_ERROR");
        failure(new DataIntegrityViolationException("private_db"), 500, "INTERNAL_SERVER_ERROR");
    }
}
