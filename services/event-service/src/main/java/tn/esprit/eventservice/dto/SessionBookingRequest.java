package tn.esprit.eventservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Temporary request DTO accepting userId for local testing until Keycloak/Gateway
 * authentication is integrated.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SessionBookingRequest {

    @NotBlank(message = "User identifier is required")
    @Size(max = 64, message = "User identifier must not exceed 64 characters")
    private String userId;
}
