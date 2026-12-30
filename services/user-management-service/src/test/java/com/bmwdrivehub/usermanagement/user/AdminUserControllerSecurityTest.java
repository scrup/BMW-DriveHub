package com.bmwdrivehub.usermanagement.user;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import com.bmwdrivehub.usermanagement.config.SecurityConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(AdminUserController.class)
@Import(SecurityConfiguration.class)
@TestPropertySource(properties = {
        "keycloak.issuer-uri=http://localhost:8081/realms/car-platform",
        "keycloak.jwks-uri=http://localhost:8081/realms/car-platform/protocol/openid-connect/certs",
        "keycloak.audience=car-platform-gateway"
})
class AdminUserControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private KeycloakUserService keycloakUserService;

    @Autowired
    private Converter<Jwt, Collection<GrantedAuthority>> realmAuthoritiesConverter;

    @Test
    void rejectsRequestsWithoutAnAdministratorToken() throws Exception {
        mockMvc.perform(get("/api/admin/users"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsAuthenticatedNonAdministrators() throws Exception {
        mockMvc.perform(get("/api/admin/users")
                        .with(jwt().jwt(token -> token.claim(
                                "realm_access",
                                Map.of("roles", List.of("CUSTOMER"))))
                                .authorities(realmAuthoritiesConverter)))
                .andExpect(status().isForbidden());
    }

    @Test
    void allowsAdministratorsToReadUsers() throws Exception {
        when(keycloakUserService.listUsers(null, 0, 50)).thenReturn(List.of());

        mockMvc.perform(get("/api/admin/users")
                        .with(jwt().jwt(token -> token.claim(
                                "realm_access",
                                Map.of("roles", List.of("ADMIN"))))
                                .authorities(realmAuthoritiesConverter)))
                .andExpect(status().isOk());

        verify(keycloakUserService).listUsers(null, 0, 50);
    }

    @Test
    void onlyAdminsCanCreateTechnicians() throws Exception {
        for (String role : List.of("CUSTOMER", "TECHNICIEN", "ADMIN")) {
            mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                            .post("/api/admin/users")
                            .contentType("application/json")
                            .content("""
                                    {"username":"mechanic","role":"TECHNICIEN","enabled":true}
                                    """)
                            .with(jwt().jwt(token -> token.claim("realm_access", Map.of("roles", List.of(role))))
                                    .authorities(realmAuthoritiesConverter)))
                    .andExpect(status().is(role.equals("ADMIN") ? 201 : 403));
        }
        verify(keycloakUserService).createUser(new KeycloakUserInput(
                "mechanic", null, null, null, true, "TECHNICIEN", null));
    }
}
