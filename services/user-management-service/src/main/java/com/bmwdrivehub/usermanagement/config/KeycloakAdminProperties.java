package com.bmwdrivehub.usermanagement.config;

import java.net.URI;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "keycloak.admin")
public record KeycloakAdminProperties(
        @NotNull URI baseUrl,
        @NotBlank String realm,
        @NotBlank String clientId,
        String clientSecret) {

    public boolean configured() {
        return clientSecret != null && !clientSecret.isBlank();
    }
}
