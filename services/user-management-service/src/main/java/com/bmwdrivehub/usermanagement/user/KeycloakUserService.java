package com.bmwdrivehub.usermanagement.user;

import java.net.URI;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.bmwdrivehub.usermanagement.config.KeycloakAdminProperties;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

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
        return users.stream().map(user -> toResponse(user, adminToken)).toList();
    }

    public KeycloakUserResponse createUser(KeycloakUserInput input) {
        if (input.password() == null || input.password().isBlank() || input.password().length() < 8) {
            throw new KeycloakAdminException("A temporary password of at least 8 characters is required.");
        }
        String adminToken = requestAdminToken();
        KeycloakWriteUser user = new KeycloakWriteUser(
                input.username(), input.firstName(), input.lastName(), input.email(), input.enabled());
        URI location;
        try {
            location = restClient.post()
                    .uri("/admin/realms/{realm}/users", properties.realm())
                    .headers(headers -> headers.setBearerAuth(adminToken))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(user)
                    .retrieve()
                    .toBodilessEntity()
                    .getHeaders()
                    .getLocation();
        } catch (RestClientResponseException exception) {
            throw keycloakFailure("creating the user", exception);
        }
        String id = userIdFromLocation(location);
        try {
            resetPassword(adminToken, id, input.password());
        } catch (RestClientResponseException exception) {
            throw keycloakFailure("setting the user's temporary password", exception);
        }
        setManagedRole(adminToken, id, input.role());
        return getUser(adminToken, id);
    }

    public KeycloakUserResponse updateUser(String id, KeycloakUserInput input) {
        String adminToken = requestAdminToken();
        KeycloakWriteUser user = new KeycloakWriteUser(
                input.username(), input.firstName(), input.lastName(), input.email(), input.enabled());
        try {
            restClient.put()
                    .uri("/admin/realms/{realm}/users/{id}", properties.realm(), id)
                    .headers(headers -> headers.setBearerAuth(adminToken))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(user)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException exception) {
            throw keycloakFailure("updating the user's profile", exception);
        }
        if (input.password() != null && !input.password().isBlank()) {
            if (input.password().length() < 8) {
                throw new KeycloakAdminException("A temporary password must be at least 8 characters.");
            }
            try {
                resetPassword(adminToken, id, input.password());
            } catch (RestClientResponseException exception) {
                throw keycloakFailure("resetting the user's password", exception);
            }
        }
        setManagedRole(adminToken, id, input.role());
        return getUser(adminToken, id);
    }

    public void deleteUser(String id) {
        String adminToken = requestAdminToken();
        try {
            restClient.delete()
                    .uri("/admin/realms/{realm}/users/{id}", properties.realm(), id)
                    .headers(headers -> headers.setBearerAuth(adminToken))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException exception) {
            throw new KeycloakAdminException(
                    "Keycloak user deletion failed (HTTP " + exception.getStatusCode().value() + ").",
                    exception);
        }
    }

    private KeycloakUserResponse getUser(String adminToken, String id) {
        KeycloakUserRepresentation user = restClient.get()
                .uri("/admin/realms/{realm}/users/{id}", properties.realm(), id)
                .headers(headers -> headers.setBearerAuth(adminToken))
                .retrieve()
                .body(KeycloakUserRepresentation.class);
        if (user == null) {
            throw new KeycloakAdminException("Keycloak returned an empty user response.");
        }
        return toResponse(user, adminToken);
    }

    private KeycloakUserResponse toResponse(KeycloakUserRepresentation user, String adminToken) {
        List<KeycloakRoleRepresentation> roles = restClient.get()
                .uri("/admin/realms/{realm}/users/{id}/role-mappings/realm", properties.realm(), user.id())
                .headers(headers -> headers.setBearerAuth(adminToken))
                .retrieve()
                .body(new ParameterizedTypeReference<>() {
                });
        String role = roles == null ? "CUSTOMER" : roles.stream()
                .map(KeycloakRoleRepresentation::name)
                .filter(name -> "ADMIN".equalsIgnoreCase(name) || "TECHNICIEN".equalsIgnoreCase(name))
                .findFirst()
                .orElse("CUSTOMER");
        return new KeycloakUserResponse(
                user.id(), user.username(), user.firstName(), user.lastName(), user.email(),
                user.enabled(), role, user.emailVerified(), user.createdTimestamp());
    }

    private void setManagedRole(String adminToken, String id, String desiredRole) {
        KeycloakRoleRepresentation role;
        try {
            role = restClient.get()
                    .uri("/admin/realms/{realm}/roles/{roleName}", properties.realm(), desiredRole)
                    .headers(headers -> headers.setBearerAuth(adminToken))
                    .retrieve()
                    .body(KeycloakRoleRepresentation.class);
        } catch (RestClientResponseException exception) {
            throw keycloakFailure("reading the target realm role (check realm-management view-realm)", exception);
        }
        if (role == null) {
            throw new KeycloakAdminException("Keycloak role was not found: " + desiredRole);
        }

        List<KeycloakRoleRepresentation> current;
        try {
            current = restClient.get()
                    .uri("/admin/realms/{realm}/users/{id}/role-mappings/realm", properties.realm(), id)
                    .headers(headers -> headers.setBearerAuth(adminToken))
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {
                    });
        } catch (RestClientResponseException exception) {
            throw keycloakFailure("reading the user's realm role mappings", exception);
        }

        if (current != null && current.stream().anyMatch(item -> desiredRole.equalsIgnoreCase(item.name()))) {
            return;
        }
        if (current != null) {
            List<KeycloakRoleRepresentation> managed = current.stream()
                    .filter(item -> "ADMIN".equalsIgnoreCase(item.name()) || "CUSTOMER".equalsIgnoreCase(item.name())
                            || "TECHNICIEN".equalsIgnoreCase(item.name()))
                    .toList();
            if (!managed.isEmpty()) {
                try {
                    restClient.method(org.springframework.http.HttpMethod.DELETE)
                            .uri("/admin/realms/{realm}/users/{id}/role-mappings/realm", properties.realm(), id)
                            .headers(headers -> headers.setBearerAuth(adminToken))
                            .contentType(MediaType.APPLICATION_JSON)
                            .body(managed)
                            .retrieve()
                            .toBodilessEntity();
                } catch (RestClientResponseException exception) {
                    throw keycloakFailure("removing the user's previous role", exception);
                }
            }
        }
        try {
            restClient.post()
                    .uri("/admin/realms/{realm}/users/{id}/role-mappings/realm", properties.realm(), id)
                    .headers(headers -> headers.setBearerAuth(adminToken))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(List.of(role))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException exception) {
            throw keycloakFailure("assigning the user's requested role", exception);
        }
    }

    private void resetPassword(String adminToken, String id, String password) {
        restClient.put()
                .uri("/admin/realms/{realm}/users/{id}/reset-password", properties.realm(), id)
                .headers(headers -> headers.setBearerAuth(adminToken))
                .contentType(MediaType.APPLICATION_JSON)
                .body(new KeycloakCredential("password", password, true))
                .retrieve()
                .toBodilessEntity();
    }

    private String userIdFromLocation(URI location) {
        if (location == null || location.getPath() == null) {
            throw new KeycloakAdminException("Keycloak did not return the created user's ID.");
        }
        String path = location.getPath();
        return path.substring(path.lastIndexOf('/') + 1);
    }

    private KeycloakAdminException keycloakFailure(String action, RestClientResponseException exception) {
        String responseBody = exception.getResponseBodyAsString()
                .replaceAll("[\\r\\n\\t]+", " ")
                .trim();
        if (responseBody.length() > 500) {
            responseBody = responseBody.substring(0, 500) + "…";
        }
        String detail = "Keycloak failed while " + action + " (HTTP "
                + exception.getStatusCode().value() + ")";
        if (!responseBody.isBlank()) {
            detail += ": " + responseBody;
        }
        return new KeycloakAdminException(detail, exception);
    }

    private String requestAdminToken() {
        if (!properties.configured()) {
            throw new DirectoryNotConfiguredException();
        }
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

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private record KeycloakWriteUser(
            String username,
            String firstName,
            String lastName,
            String email,
            boolean enabled) {
    }

    private record KeycloakCredential(String type, String value, boolean temporary) {
    }

    private record KeycloakRoleRepresentation(String id, String name) {
    }
}
