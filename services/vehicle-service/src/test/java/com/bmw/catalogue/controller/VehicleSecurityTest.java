package com.bmw.catalogue.controller;

import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.bmw.catalogue.config.VehicleSecurityConfiguration;
import com.bmw.catalogue.service.VehicleService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(VehicleController.class)
@Import(VehicleSecurityConfiguration.class)
class VehicleSecurityTest {

    @Autowired
    private MockMvc mvc;

    @MockBean
    private VehicleService service;

    @Test
    void rejectsWriteWithoutJwt() throws Exception {
        mvc.perform(delete("/api/v1/vehicles/{id}", UUID.randomUUID()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsCustomerRoleFromAdminWrite() throws Exception {
        mvc.perform(delete("/api/v1/vehicles/{id}", UUID.randomUUID())
                        .with(jwt()
                                .jwt(token -> token.claim(
                                        "realm_access",
                                        Map.of("roles", List.of("CUSTOMER"))))
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void allowsAdminRoleThroughToVehicleService() throws Exception {
        UUID id = UUID.randomUUID();
        mvc.perform(delete("/api/v1/vehicles/{id}", id)
                        .with(jwt()
                                .jwt(token -> token.claim(
                                        "realm_access",
                                        Map.of("roles", List.of("ADMIN"))))
                                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isNoContent());

        verify(service).remove(id);
    }
}
