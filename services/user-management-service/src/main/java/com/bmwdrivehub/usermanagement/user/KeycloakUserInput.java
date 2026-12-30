package com.bmwdrivehub.usermanagement.user;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record KeycloakUserInput(
        @NotBlank @Size(max = 100) String username,
        @Size(max = 100) String firstName,
        @Size(max = 100) String lastName,
        @Email @Size(max = 255) String email,
        boolean enabled,
        @Schema(allowableValues = {"ADMIN", "CUSTOMER", "TECHNICIEN"}) @NotBlank @Pattern(regexp = "ADMIN|CUSTOMER|TECHNICIEN") String role,
        @Schema(format = "password", accessMode = Schema.AccessMode.WRITE_ONLY)
        @Size(max = 128) String password) {
}
