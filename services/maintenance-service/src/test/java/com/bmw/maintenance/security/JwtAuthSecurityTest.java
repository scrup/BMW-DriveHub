package com.bmw.maintenance.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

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
@TestPropertySource(properties = "MAINTENANCE_AUTH_MODE=jwt")
@Import({
    SecurityConfig.class,
    MaintenanceAuthProperties.class,
    MaintenanceService.class,
    MaintenanceMapper.class,
    GlobalExceptionHandler.class
})
class JwtAuthSecurityTest {

    private static final String VEHICLE_ID = "11111111-1111-1111-1111-111111111111";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MaintenanceAuthProperties authProperties;

    @MockitoBean
    private MaintenanceRepository repository;

    @MockitoBean
    private VehicleCatalogueLookupService vehicleCatalogue;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Test
    void jwtModeIsDefaultAndIgnoresProxyHeaders() throws Exception {
        assertThat(authProperties.isProxyMode()).isFalse();

        mockMvc.perform(get("/api/maintenance/my-requests")
                .header(InternalProxyAuthFilter.HEADER_SECRET,
                        "some-random-secret-0123456789abcdef0123456789abcdef")
                .header(InternalProxyAuthFilter.HEADER_CLIENT_ID, "admin-1")
                .header(InternalProxyAuthFilter.HEADER_ROLE, "ADMIN"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsMissingOrInvalidBearerToken() throws Exception {
        mockMvc.perform(get("/api/maintenance/my-requests"))
                .andExpect(status().isUnauthorized());

        when(jwtDecoder.decode("invalid-token")).thenThrow(new BadJwtException("bad"));

        mockMvc.perform(get("/api/maintenance/my-requests")
                .header("Authorization", "Bearer invalid-token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void customerJwtCanCreateAndListOwnRequestsButNotAdminRoutesOrSpoofClientId() throws Exception {
        when(vehicleCatalogue.requireVehicle(anyString()))
                .thenReturn(new VehicleSummary(UUID.fromString(VEHICLE_ID), "VIN-1", "BMW i4"));
        when(repository.save(any(MaintenanceRequest.class))).thenAnswer(invocation -> {
            MaintenanceRequest req = invocation.getArgument(0);
            req.setId("jwt-req-1");
            return req;
        });
        MaintenanceRequest own = new MaintenanceRequest();
        own.setId("jwt-req-1");
        own.setClientId("jwt-customer");
        when(repository.findByClientId("jwt-customer")).thenReturn(List.of(own));

        mockMvc.perform(post("/api/maintenance")
                .with(jwt()
                        .jwt(j -> j.subject("jwt-customer"))
                        .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                .contentType(MediaType.APPLICATION_JSON)
                .content(payload(null)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.clientId").value("jwt-customer"));

        mockMvc.perform(post("/api/maintenance")
                .with(jwt()
                        .jwt(j -> j.subject("jwt-customer"))
                        .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                .contentType(MediaType.APPLICATION_JSON)
                .content(payload("someone-else")))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/maintenance/my-requests")
                .with(jwt()
                        .jwt(j -> j.subject("jwt-customer"))
                        .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].clientId").value("jwt-customer"));

        mockMvc.perform(get("/api/maintenance")
                .with(jwt()
                        .jwt(j -> j.subject("jwt-customer"))
                        .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminJwtMapsKeycloakRealmAccessRoleAndCanListAll() throws Exception {
        Jwt adminJwt = Jwt.withTokenValue("admin-jwt")
                .header("alg", "RS256")
                .subject("admin-sub")
                .claim("realm_access", Map.of("roles", List.of("ADMIN")))
                .build();
        when(jwtDecoder.decode("admin-jwt")).thenReturn(adminJwt);
        when(repository.findAll()).thenReturn(List.of());

        mockMvc.perform(get("/api/maintenance")
                .header("Authorization", "Bearer admin-jwt"))
                .andExpect(status().isOk());
    }

    private String payload(String clientId) {
        String clientField = clientId == null ? "" : ",\"clientId\":\"" + clientId + "\"";
        return "{\"vehicleId\":\"" + VEHICLE_ID + "\","
                + "\"description\":\"Oil service\","
                + "\"maintenanceType\":\"PREVENTIVE\","
                + "\"priority\":\"LOW\""
                + clientField + "}";
    }
}
