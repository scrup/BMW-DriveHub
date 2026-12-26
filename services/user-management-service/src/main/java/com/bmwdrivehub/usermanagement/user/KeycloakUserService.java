package com.bmwdrivehub.usermanagement.user;

import java.util.List;

import com.bmwdrivehub.usermanagement.config.KeycloakAdminProperties;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestClient;

@Service
public class KeycloakUserService {

    private final RestClient restClient;
    private final KeycloakAdminProperties properties;

    public KeycloakUserService(RestClient.Builder restClientBuilder, KeycloakAdminProperties properties) {
        this.restClient = restClientBuilder.baseUrl(properties.baseUrl().toString()).build();
        this.properties = properties;
    }

    public List<KeycloakUserResponse> listUsers(String search, int first, int max) {
        String adminToken = requestAdminToken();
        List<KeycloakUserRepresentation> users;
        try {
            users = restClient.get()
                    .uri(uriBuilder -> {
                        var builder = uriBuilder
                                .path("/admin/realms/{realm}/users")
                                .queryParam("first", first)
                                .queryParam("max", max);
                        if (search != null && !search.isBlank()) {
                            builder.queryParam("search", search);
                        }
                        return builder.build(properties.realm());
                    })
                    .headers(headers -> headers.setBearerAuth(adminToken))
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {
                    });
        } catch (RestClientResponseException exception) {
            throw new KeycloakAdminException(
                    "Keycloak users endpoint rejected the service token (HTTP "
                            + exception.getStatusCode().value() + ").",
                    exception);
        }
        if (users == null) {
            throw new KeycloakAdminException("Keycloak returned an empty user-list response.");
        }
        return users.stream()
                .map(user -> new KeycloakUserResponse(
                        user.id(),
                        user.username(),
                        user.firstName(),
                        user.lastName(),
                        user.email(),
                        user.enabled(),
                        user.emailVerified(),
                        user.createdTimestamp()))
                .toList();
    }

    private String requestAdminToken() {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "client_credentials");
        form.add("client_id", properties.clientId());
        form.add("client_secret", properties.clientSecret());
        form.add("scope", "kc-admin-api");

        KeycloakAdminToken token;
        try {
            token = restClient.post()
                    .uri("/realms/{realm}/protocol/openid-connect/token", properties.realm())
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(KeycloakAdminToken.class);
        } catch (RestClientResponseException exception) {
            throw new KeycloakAdminException(
                    "Keycloak token endpoint rejected the service credentials (HTTP "
                            + exception.getStatusCode().value() + ").",
                    exception);
        }
        if (token == null || token.accessToken() == null || token.accessToken().isBlank()) {
            throw new KeycloakAdminException("Keycloak did not return a service account token.");
        }
        return token.accessToken();
    }
}
