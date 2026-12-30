package com.bmw.maintenance.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.bmw.maintenance.client.VehicleCatalogueClient.VehicleSummary;
import com.bmw.maintenance.config.InternalProxyAuthFilter;
import com.bmw.maintenance.config.MaintenanceAuthProperties;
import com.bmw.maintenance.config.SecurityConfig;
import com.bmw.maintenance.controller.MaintenanceController;
import com.bmw.maintenance.entity.MaintenanceRequest;
import com.bmw.maintenance.exception.GlobalExceptionHandler;
import com.bmw.maintenance.mapper.MaintenanceMapper;
import com.bmw.maintenance.repository.MaintenanceRepository;
import com.bmw.maintenance.service.MaintenanceService;
import com.bmw.maintenance.service.VehicleCatalogueLookupService;

@WebMvcTest(MaintenanceController.class)
@Import({
    SecurityConfig.class,
    MaintenanceAuthProperties.class,
    MaintenanceService.class,
    MaintenanceMapper.class,
    GlobalExceptionHandler.class
})
@TestPropertySource(properties = {
    "MAINTENANCE_AUTH_MODE=proxy",
    "MAINTENANCE_PROXY_SECRET=test-only-proxy-secret-0123456789abcdef0123456789abcdef0123456789"
})
class ProxyAuthSecurityTest {

    private static final String TEST_SECRET =
            "test-only-proxy-secret-0123456789abcdef0123456789abcdef0123456789";
    private static final String WRONG_SECRET =
            "wrong-test-proxy-secret-0123456789abcdef0123456789abcdef0123456789";
    private static final String VEHICLE_ID = "11111111-1111-1111-1111-111111111111";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ApplicationContext applicationContext;

    @MockitoBean
    private MaintenanceRepository repository;

    @MockitoBean
    private VehicleCatalogueLookupService vehicleCatalogue;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    private final Map<String, MaintenanceRequest> store = new ConcurrentHashMap<>();
    private final AtomicInteger idSeq = new AtomicInteger(1);

    @BeforeEach
    void setUpInMemoryRepository() {
        store.clear();
        idSeq.set(1);

        when(vehicleCatalogue.requireVehicle(anyString())).thenAnswer(invocation ->
                new VehicleSummary(UUID.fromString(invocation.getArgument(0)), "VIN-TEST", "BMW X5"));

        when(repository.save(any(MaintenanceRequest.class))).thenAnswer(invocation -> {
            MaintenanceRequest req = invocation.getArgument(0);
            if (req.getId() == null) {
                req.setId("req-" + idSeq.getAndIncrement());
            }
            store.put(req.getId(), req);
            return req;
        });
        when(repository.findAll()).thenAnswer(invocation -> new ArrayList<>(store.values()));
        when(repository.findById(anyString())).thenAnswer(invocation ->
                Optional.ofNullable(store.get(invocation.getArgument(0))));
        when(repository.findByClientId(anyString())).thenAnswer(invocation -> {
            String clientId = invocation.getArgument(0);
            return store.values().stream()
                    .filter(r -> clientId.equals(r.getClientId()))
                    .toList();
        });
        when(repository.findByTechnicianId(anyString())).thenAnswer(invocation -> {
            String technicianId = invocation.getArgument(0);
            return store.values().stream()
                    .filter(r -> technicianId.equals(r.getTechnicianId()))
                    .toList();
        });
    }

    @Test
    void internalProxyFilterIsNotDoubleRegisteredAsServletFilter() {
        Map<String, FilterRegistrationBean> beans =
                applicationContext.getBeansOfType(FilterRegistrationBean.class);

        assertThat(beans.values())
                .noneMatch(bean -> bean.getFilter() instanceof InternalProxyAuthFilter);
    }

    @Test
    void filterOnlyTargetsMaintenanceRoutes() {
        InternalProxyAuthFilter filter = new InternalProxyAuthFilter(
                MaintenanceAuthProperties.sha256(TEST_SECRET));

        assertThat(invokeShouldNotFilter(filter, "/actuator/health")).isTrue();
        assertThat(invokeShouldNotFilter(filter, "/swagger-ui.html")).isTrue();
        assertThat(invokeShouldNotFilter(filter, "/v3/api-docs")).isTrue();
        assertThat(invokeShouldNotFilter(filter, "/api/maintenance-other")).isTrue();
        assertThat(invokeShouldNotFilter(filter, "/api/maintenance")).isFalse();
        assertThat(invokeShouldNotFilter(filter, "/api/maintenance/my-requests")).isFalse();
        assertThat(invokeShouldNotFilter(filter, "/api/maintenance/123/assign")).isFalse();
    }

    @Test
    void rejectsUnauthenticatedRequest() throws Exception {
        mockMvc.perform(get("/api/maintenance/my-requests"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsMissingOrWrongOrAmbiguousOrDuplicateHeadersWithoutLeakingSecret() throws Exception {
        // Missing secret
        assertUnauthorizedWithoutSecrets(mockMvc.perform(get("/api/maintenance/my-requests")
                .header(InternalProxyAuthFilter.HEADER_CLIENT_ID, "client-a")
                .header(InternalProxyAuthFilter.HEADER_ROLE, "CUSTOMER"))
                .andExpect(status().isUnauthorized())
                .andReturn());

        // Missing client id
        assertUnauthorizedWithoutSecrets(mockMvc.perform(get("/api/maintenance/my-requests")
                .header(InternalProxyAuthFilter.HEADER_SECRET, TEST_SECRET)
                .header(InternalProxyAuthFilter.HEADER_ROLE, "CUSTOMER"))
                .andExpect(status().isUnauthorized())
                .andReturn());

        // Missing role
        assertUnauthorizedWithoutSecrets(mockMvc.perform(get("/api/maintenance/my-requests")
                .header(InternalProxyAuthFilter.HEADER_SECRET, TEST_SECRET)
                .header(InternalProxyAuthFilter.HEADER_CLIENT_ID, "client-a"))
                .andExpect(status().isUnauthorized())
                .andReturn());

        // Wrong secret
        assertUnauthorizedWithoutSecrets(mockMvc.perform(get("/api/maintenance/my-requests")
                .header(InternalProxyAuthFilter.HEADER_SECRET, WRONG_SECRET)
                .header(InternalProxyAuthFilter.HEADER_CLIENT_ID, "client-a")
                .header(InternalProxyAuthFilter.HEADER_ROLE, "ADMIN"))
                .andExpect(status().isUnauthorized())
                .andReturn());

        // Empty secret
        mockMvc.perform(get("/api/maintenance/my-requests")
                .header(InternalProxyAuthFilter.HEADER_SECRET, "")
                .header(InternalProxyAuthFilter.HEADER_CLIENT_ID, "client-a")
                .header(InternalProxyAuthFilter.HEADER_ROLE, "ADMIN"))
                .andExpect(status().isUnauthorized());

        // Duplicate secret
        mockMvc.perform(get("/api/maintenance/my-requests")
                .header(InternalProxyAuthFilter.HEADER_SECRET, TEST_SECRET)
                .header(InternalProxyAuthFilter.HEADER_SECRET, TEST_SECRET)
                .header(InternalProxyAuthFilter.HEADER_CLIENT_ID, "client-a")
                .header(InternalProxyAuthFilter.HEADER_ROLE, "CUSTOMER"))
                .andExpect(status().isUnauthorized());

        // Duplicate clientId
        mockMvc.perform(get("/api/maintenance/my-requests")
                .header(InternalProxyAuthFilter.HEADER_SECRET, TEST_SECRET)
                .header(InternalProxyAuthFilter.HEADER_CLIENT_ID, "client-a")
                .header(InternalProxyAuthFilter.HEADER_CLIENT_ID, "client-b")
                .header(InternalProxyAuthFilter.HEADER_ROLE, "CUSTOMER"))
                .andExpect(status().isUnauthorized());

        // Duplicate role
        mockMvc.perform(get("/api/maintenance/my-requests")
                .header(InternalProxyAuthFilter.HEADER_SECRET, TEST_SECRET)
                .header(InternalProxyAuthFilter.HEADER_CLIENT_ID, "client-a")
                .header(InternalProxyAuthFilter.HEADER_ROLE, "CUSTOMER")
                .header(InternalProxyAuthFilter.HEADER_ROLE, "ADMIN"))
                .andExpect(status().isUnauthorized());

        // Concatenated role
        mockMvc.perform(get("/api/maintenance/my-requests")
                .header(InternalProxyAuthFilter.HEADER_SECRET, TEST_SECRET)
                .header(InternalProxyAuthFilter.HEADER_CLIENT_ID, "client-a")
                .header(InternalProxyAuthFilter.HEADER_ROLE, "ADMIN,CUSTOMER"))
                .andExpect(status().isUnauthorized());

        // Concatenated clientId
        mockMvc.perform(get("/api/maintenance/my-requests")
                .header(InternalProxyAuthFilter.HEADER_SECRET, TEST_SECRET)
                .header(InternalProxyAuthFilter.HEADER_CLIENT_ID, "client-a,client-b")
                .header(InternalProxyAuthFilter.HEADER_ROLE, "CUSTOMER"))
                .andExpect(status().isUnauthorized());

        // The technician role is accepted by the internal proxy identity.
        mockMvc.perform(get("/api/maintenance/my-requests")
                .header(InternalProxyAuthFilter.HEADER_SECRET, TEST_SECRET)
                .header(InternalProxyAuthFilter.HEADER_CLIENT_ID, "client-a")
                .header(InternalProxyAuthFilter.HEADER_ROLE, "TECHNICIEN"))
                .andExpect(status().isOk());
    }

    @Test
    void rejectsMixedBearerAndProxyHeadersWithNoJwtFallback() throws Exception {
        Jwt validJwt = Jwt.withTokenValue("valid-token")
                .header("alg", "RS256")
                .subject("jwt-user")
                .claim("realm_access", Map.of("roles", List.of("ADMIN")))
                .build();
        when(jwtDecoder.decode("valid-token")).thenReturn(validJwt);

        // Valid proxy + Bearer -> 401
        mockMvc.perform(get("/api/maintenance/my-requests")
                .header("Authorization", "Bearer valid-token")
                .header(InternalProxyAuthFilter.HEADER_SECRET, TEST_SECRET)
                .header(InternalProxyAuthFilter.HEADER_CLIENT_ID, "client-a")
                .header(InternalProxyAuthFilter.HEADER_ROLE, "CUSTOMER"))
                .andExpect(status().isUnauthorized());

        // Invalid proxy + valid Bearer -> 401 (no fallback to JWT)
        mockMvc.perform(get("/api/maintenance/my-requests")
                .header("Authorization", "Bearer valid-token")
                .header(InternalProxyAuthFilter.HEADER_SECRET, WRONG_SECRET)
                .header(InternalProxyAuthFilter.HEADER_CLIENT_ID, "client-a")
                .header(InternalProxyAuthFilter.HEADER_ROLE, "ADMIN"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void customerEnforcesOwnClientIdAndIsolatesRequestsBetweenTwoClients() throws Exception {
        // Customer A creates without clientId -> forced to client-a
        mockMvc.perform(post("/api/maintenance")
                .contentType(MediaType.APPLICATION_JSON)
                .header(InternalProxyAuthFilter.HEADER_SECRET, TEST_SECRET)
                .header(InternalProxyAuthFilter.HEADER_CLIENT_ID, "client-a")
                .header(InternalProxyAuthFilter.HEADER_ROLE, "CUSTOMER")
                .content(createPayload(null)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.clientId").value("client-a"));

        // Customer A creates with spoofed client-b -> 403 and not saved
        mockMvc.perform(post("/api/maintenance")
                .contentType(MediaType.APPLICATION_JSON)
                .header(InternalProxyAuthFilter.HEADER_SECRET, TEST_SECRET)
                .header(InternalProxyAuthFilter.HEADER_CLIENT_ID, "client-a")
                .header(InternalProxyAuthFilter.HEADER_ROLE, "CUSTOMER")
                .content(createPayload("client-b")))
                .andExpect(status().isForbidden());
        assertThat(store).hasSize(1);

        // Customer B creates own request
        mockMvc.perform(post("/api/maintenance")
                .contentType(MediaType.APPLICATION_JSON)
                .header(InternalProxyAuthFilter.HEADER_SECRET, TEST_SECRET)
                .header(InternalProxyAuthFilter.HEADER_CLIENT_ID, "client-b")
                .header(InternalProxyAuthFilter.HEADER_ROLE, "CUSTOMER")
                .content(createPayload("client-b")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.clientId").value("client-b"));

        // Isolation on /my-requests
        mockMvc.perform(get("/api/maintenance/my-requests")
                .header(InternalProxyAuthFilter.HEADER_SECRET, TEST_SECRET)
                .header(InternalProxyAuthFilter.HEADER_CLIENT_ID, "client-a")
                .header(InternalProxyAuthFilter.HEADER_ROLE, "CUSTOMER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].clientId").value("client-a"));

        mockMvc.perform(get("/api/maintenance/my-requests")
                .header(InternalProxyAuthFilter.HEADER_SECRET, TEST_SECRET)
                .header(InternalProxyAuthFilter.HEADER_CLIENT_ID, "client-b")
                .header(InternalProxyAuthFilter.HEADER_ROLE, "CUSTOMER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].clientId").value("client-b"));
    }

    @Test
    void customerCanEditOwnPendingRequestButCannotUseAdminActionsOrEditAnotherCustomerRequest() throws Exception {
        mockMvc.perform(post("/api/maintenance")
                .contentType(MediaType.APPLICATION_JSON)
                .header(InternalProxyAuthFilter.HEADER_SECRET, TEST_SECRET)
                .header(InternalProxyAuthFilter.HEADER_CLIENT_ID, "client-a")
                .header(InternalProxyAuthFilter.HEADER_ROLE, "CUSTOMER")
                .content(createPayload(null)))
                .andExpect(status().isCreated());

        String id = store.keySet().iterator().next();
        String futureDate = Instant.now().plus(2, ChronoUnit.DAYS).toString();

        mockMvc.perform(get("/api/maintenance")
                .header(InternalProxyAuthFilter.HEADER_SECRET, TEST_SECRET)
                .header(InternalProxyAuthFilter.HEADER_CLIENT_ID, "client-a")
                .header(InternalProxyAuthFilter.HEADER_ROLE, "CUSTOMER"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/maintenance/{id}", id)
                .header(InternalProxyAuthFilter.HEADER_SECRET, TEST_SECRET)
                .header(InternalProxyAuthFilter.HEADER_CLIENT_ID, "client-a")
                .header(InternalProxyAuthFilter.HEADER_ROLE, "CUSTOMER"))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/maintenance/{id}", id)
                .contentType(MediaType.APPLICATION_JSON)
                .header(InternalProxyAuthFilter.HEADER_SECRET, TEST_SECRET)
                .header(InternalProxyAuthFilter.HEADER_CLIENT_ID, "client-a")
                .header(InternalProxyAuthFilter.HEADER_ROLE, "CUSTOMER")
                .content(updatePayload()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.description").value("Updated maintenance"));

        mockMvc.perform(delete("/api/maintenance/{id}", id)
                .header(InternalProxyAuthFilter.HEADER_SECRET, TEST_SECRET)
                .header(InternalProxyAuthFilter.HEADER_CLIENT_ID, "client-b")
                .header(InternalProxyAuthFilter.HEADER_ROLE, "CUSTOMER"))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/maintenance/{id}/assign", id)
                .contentType(MediaType.APPLICATION_JSON)
                .header(InternalProxyAuthFilter.HEADER_SECRET, TEST_SECRET)
                .header(InternalProxyAuthFilter.HEADER_CLIENT_ID, "client-a")
                .header(InternalProxyAuthFilter.HEADER_ROLE, "CUSTOMER")
                .content("{\"technicianId\":\"tech-1\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/maintenance/{id}/schedule", id)
                .contentType(MediaType.APPLICATION_JSON)
                .header(InternalProxyAuthFilter.HEADER_SECRET, TEST_SECRET)
                .header(InternalProxyAuthFilter.HEADER_CLIENT_ID, "client-a")
                .header(InternalProxyAuthFilter.HEADER_ROLE, "CUSTOMER")
                .content("{\"scheduledDate\":\"" + futureDate + "\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/maintenance/{id}/start", id)
                .header(InternalProxyAuthFilter.HEADER_SECRET, TEST_SECRET)
                .header(InternalProxyAuthFilter.HEADER_CLIENT_ID, "client-a")
                .header(InternalProxyAuthFilter.HEADER_ROLE, "CUSTOMER"))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/maintenance/{id}/complete", id)
                .contentType(MediaType.APPLICATION_JSON)
                .header(InternalProxyAuthFilter.HEADER_SECRET, TEST_SECRET)
                .header(InternalProxyAuthFilter.HEADER_CLIENT_ID, "client-a")
                .header(InternalProxyAuthFilter.HEADER_ROLE, "CUSTOMER")
                .content("{\"cost\":120.50,\"technicianReport\":\"Service completed by technician\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/maintenance/{id}/cancel", id)
                .header(InternalProxyAuthFilter.HEADER_SECRET, TEST_SECRET)
                .header(InternalProxyAuthFilter.HEADER_CLIENT_ID, "client-a")
                .header(InternalProxyAuthFilter.HEADER_ROLE, "CUSTOMER"))
                .andExpect(status().isOk());
    }

    @Test
    void adminWorkflowAndConflictRulesWorkThroughProxyAuth() throws Exception {
        // Admin creates for another client
        mockMvc.perform(post("/api/maintenance")
                .contentType(MediaType.APPLICATION_JSON)
                .header(InternalProxyAuthFilter.HEADER_SECRET, TEST_SECRET)
                .header(InternalProxyAuthFilter.HEADER_CLIENT_ID, "admin-1")
                .header(InternalProxyAuthFilter.HEADER_ROLE, "ADMIN")
                .content(createPayload("client-x")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.clientId").value("client-x"));

        // Admin creates for self -> visible in /my-requests
        mockMvc.perform(post("/api/maintenance")
                .contentType(MediaType.APPLICATION_JSON)
                .header(InternalProxyAuthFilter.HEADER_SECRET, TEST_SECRET)
                .header(InternalProxyAuthFilter.HEADER_CLIENT_ID, "admin-1")
                .header(InternalProxyAuthFilter.HEADER_ROLE, "ADMIN")
                .content(createPayload("admin-1")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.clientId").value("admin-1"));

        mockMvc.perform(get("/api/maintenance/my-requests")
                .header(InternalProxyAuthFilter.HEADER_SECRET, TEST_SECRET)
                .header(InternalProxyAuthFilter.HEADER_CLIENT_ID, "admin-1")
                .header(InternalProxyAuthFilter.HEADER_ROLE, "ADMIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].clientId").value("admin-1"));

        String id = "req-1";
        String futureDate = Instant.now().plus(2, ChronoUnit.DAYS).toString();

        mockMvc.perform(get("/api/maintenance")
                .header(InternalProxyAuthFilter.HEADER_SECRET, TEST_SECRET)
                .header(InternalProxyAuthFilter.HEADER_CLIENT_ID, "admin-1")
                .header(InternalProxyAuthFilter.HEADER_ROLE, "ADMIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        mockMvc.perform(get("/api/maintenance/{id}", id)
                .header(InternalProxyAuthFilter.HEADER_SECRET, TEST_SECRET)
                .header(InternalProxyAuthFilter.HEADER_CLIENT_ID, "admin-1")
                .header(InternalProxyAuthFilter.HEADER_ROLE, "ADMIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id));

        mockMvc.perform(put("/api/maintenance/{id}", id)
                .contentType(MediaType.APPLICATION_JSON)
                .header(InternalProxyAuthFilter.HEADER_SECRET, TEST_SECRET)
                .header(InternalProxyAuthFilter.HEADER_CLIENT_ID, "admin-1")
                .header(InternalProxyAuthFilter.HEADER_ROLE, "ADMIN")
                .content(updatePayload()))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/maintenance/{id}/assign", id)
                .contentType(MediaType.APPLICATION_JSON)
                .header(InternalProxyAuthFilter.HEADER_SECRET, TEST_SECRET)
                .header(InternalProxyAuthFilter.HEADER_CLIENT_ID, "admin-1")
                .header(InternalProxyAuthFilter.HEADER_ROLE, "ADMIN")
                .content("{\"technicianId\":\"tech-42\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.technicianId").value("tech-42"));

        mockMvc.perform(patch("/api/maintenance/{id}/schedule", id)
                .contentType(MediaType.APPLICATION_JSON)
                .header(InternalProxyAuthFilter.HEADER_SECRET, TEST_SECRET)
                .header(InternalProxyAuthFilter.HEADER_CLIENT_ID, "admin-1")
                .header(InternalProxyAuthFilter.HEADER_ROLE, "ADMIN")
                .content("{\"scheduledDate\":\"" + futureDate + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SCHEDULED"));

        // Conflict 409: re-scheduling a scheduled request
        mockMvc.perform(patch("/api/maintenance/{id}/schedule", id)
                .contentType(MediaType.APPLICATION_JSON)
                .header(InternalProxyAuthFilter.HEADER_SECRET, TEST_SECRET)
                .header(InternalProxyAuthFilter.HEADER_CLIENT_ID, "admin-1")
                .header(InternalProxyAuthFilter.HEADER_ROLE, "ADMIN")
                .content("{\"scheduledDate\":\"" + futureDate + "\"}"))
                .andExpect(status().isConflict());

        mockMvc.perform(patch("/api/maintenance/{id}/start", id)
                .header(InternalProxyAuthFilter.HEADER_SECRET, TEST_SECRET)
                .header(InternalProxyAuthFilter.HEADER_CLIENT_ID, "admin-1")
                .header(InternalProxyAuthFilter.HEADER_ROLE, "ADMIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"));

        mockMvc.perform(patch("/api/maintenance/{id}/complete", id)
                .contentType(MediaType.APPLICATION_JSON)
                .header(InternalProxyAuthFilter.HEADER_SECRET, TEST_SECRET)
                .header(InternalProxyAuthFilter.HEADER_CLIENT_ID, "admin-1")
                .header(InternalProxyAuthFilter.HEADER_ROLE, "ADMIN")
                .content("{\"cost\":250.00,\"technicianReport\":\"Completed OK\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        // Conflict 409: cancelling or deleting a completed request
        mockMvc.perform(patch("/api/maintenance/{id}/cancel", id)
                .header(InternalProxyAuthFilter.HEADER_SECRET, TEST_SECRET)
                .header(InternalProxyAuthFilter.HEADER_CLIENT_ID, "admin-1")
                .header(InternalProxyAuthFilter.HEADER_ROLE, "ADMIN"))
                .andExpect(status().isConflict());

        mockMvc.perform(delete("/api/maintenance/{id}", id)
                .header(InternalProxyAuthFilter.HEADER_SECRET, TEST_SECRET)
                .header(InternalProxyAuthFilter.HEADER_CLIENT_ID, "admin-1")
                .header(InternalProxyAuthFilter.HEADER_ROLE, "ADMIN"))
                .andExpect(status().isConflict());

        // Admin can still update details after the request is completed.
        mockMvc.perform(put("/api/maintenance/{id}", id)
                .contentType(MediaType.APPLICATION_JSON)
                .header(InternalProxyAuthFilter.HEADER_SECRET, TEST_SECRET)
                .header(InternalProxyAuthFilter.HEADER_CLIENT_ID, "admin-1")
                .header(InternalProxyAuthFilter.HEADER_ROLE, "ADMIN")
                .content(updatePayload()))
                .andExpect(status().isOk());

        // Delete pending req-2 works
        mockMvc.perform(delete("/api/maintenance/{id}", "req-2")
                .header(InternalProxyAuthFilter.HEADER_SECRET, TEST_SECRET)
                .header(InternalProxyAuthFilter.HEADER_CLIENT_ID, "admin-1")
                .header(InternalProxyAuthFilter.HEADER_ROLE, "ADMIN"))
                .andExpect(status().isNoContent());
    }

    @Test
    void technicianCanWorkOnlyOnAssignedRequests() throws Exception {
        String futureDate = Instant.now().plus(2, ChronoUnit.DAYS).toString();
        mockMvc.perform(post("/api/maintenance")
                .contentType(MediaType.APPLICATION_JSON)
                .header(InternalProxyAuthFilter.HEADER_SECRET, TEST_SECRET)
                .header(InternalProxyAuthFilter.HEADER_CLIENT_ID, "admin-1")
                .header(InternalProxyAuthFilter.HEADER_ROLE, "ADMIN")
                .content(createPayload("client-a")))
                .andExpect(status().isCreated());
        String id = "req-1";

        mockMvc.perform(patch("/api/maintenance/{id}/assign", id)
                .contentType(MediaType.APPLICATION_JSON)
                .header(InternalProxyAuthFilter.HEADER_SECRET, TEST_SECRET)
                .header(InternalProxyAuthFilter.HEADER_CLIENT_ID, "admin-1")
                .header(InternalProxyAuthFilter.HEADER_ROLE, "ADMIN")
                .content("{\"technicianId\":\"tech-1\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(patch("/api/maintenance/{id}/schedule", id)
                .contentType(MediaType.APPLICATION_JSON)
                .header(InternalProxyAuthFilter.HEADER_SECRET, TEST_SECRET)
                .header(InternalProxyAuthFilter.HEADER_CLIENT_ID, "admin-1")
                .header(InternalProxyAuthFilter.HEADER_ROLE, "ADMIN")
                .content("{\"scheduledDate\":\"" + futureDate + "\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/maintenance/my-requests")
                .header(InternalProxyAuthFilter.HEADER_SECRET, TEST_SECRET)
                .header(InternalProxyAuthFilter.HEADER_CLIENT_ID, "tech-1")
                .header(InternalProxyAuthFilter.HEADER_ROLE, "TECHNICIEN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].technicianId").value("tech-1"));
        mockMvc.perform(patch("/api/maintenance/{id}/start", id)
                .header(InternalProxyAuthFilter.HEADER_SECRET, TEST_SECRET)
                .header(InternalProxyAuthFilter.HEADER_CLIENT_ID, "other-tech")
                .header(InternalProxyAuthFilter.HEADER_ROLE, "TECHNICIEN"))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/maintenance/{id}/start", id)
                .header(InternalProxyAuthFilter.HEADER_SECRET, TEST_SECRET)
                .header(InternalProxyAuthFilter.HEADER_CLIENT_ID, "tech-1")
                .header(InternalProxyAuthFilter.HEADER_ROLE, "TECHNICIEN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"));
        mockMvc.perform(patch("/api/maintenance/{id}/complete", id)
                .contentType(MediaType.APPLICATION_JSON)
                .header(InternalProxyAuthFilter.HEADER_SECRET, TEST_SECRET)
                .header(InternalProxyAuthFilter.HEADER_CLIENT_ID, "tech-1")
                .header(InternalProxyAuthFilter.HEADER_ROLE, "TECHNICIEN")
                .content("{\"cost\":220.00,\"technicianReport\":\"Brake pads replaced and inspected\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));
    }

    @Test
    void directBearerJwtStillWorksInProxyModeWhenNoInternalHeadersArePresent() throws Exception {
        mockMvc.perform(post("/api/maintenance")
                .with(jwt()
                        .jwt(j -> j.subject("jwt-customer"))
                        .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                .contentType(MediaType.APPLICATION_JSON)
                .content(createPayload(null)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.clientId").value("jwt-customer"));

        mockMvc.perform(get("/api/maintenance/my-requests")
                .with(jwt()
                        .jwt(j -> j.subject("jwt-customer"))
                        .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].clientId").value("jwt-customer"));
    }

    private void assertUnauthorizedWithoutSecrets(MvcResult result) throws Exception {
        String body = result.getResponse().getContentAsString();
        assertThat(body).doesNotContain(TEST_SECRET);
        assertThat(body).doesNotContain(WRONG_SECRET);
    }

    private boolean invokeShouldNotFilter(InternalProxyAuthFilter filter, String uri) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", uri);
        request.setServletPath(uri);
        try {
            var method = InternalProxyAuthFilter.class.getDeclaredMethod(
                    "shouldNotFilter", jakarta.servlet.http.HttpServletRequest.class);
            method.setAccessible(true);
            return (boolean) method.invoke(filter, request);
        } catch (Exception exception) {
            throw new AssertionError(exception);
        }
    }

    private String createPayload(String clientId) {
        String clientField = clientId == null ? "" : ",\"clientId\":\"" + clientId + "\"";
        return "{\"vehicleId\":\"" + VEHICLE_ID + "\","
                + "\"description\":\"Periodic maintenance\","
                + "\"maintenanceType\":\"PREVENTIVE\","
                + "\"priority\":\"MEDIUM\""
                + clientField + "}";
    }

    private String updatePayload() {
        return "{\"vehicleId\":\"" + VEHICLE_ID + "\","
                + "\"description\":\"Updated maintenance\","
                + "\"maintenanceType\":\"CORRECTIVE\","
                + "\"priority\":\"HIGH\"}";
    }
}
