package com.bmwdrivehub.usermanagement.user;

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
        @NotBlank @Pattern(regexp = "ADMIN|CUSTOMER|TECHNICIEN") String role,
        @Size(max = 128) String password) {
}
