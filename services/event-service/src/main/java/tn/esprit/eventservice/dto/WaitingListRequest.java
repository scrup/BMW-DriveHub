package tn.esprit.eventservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Temporary request DTO carrying userId for local testing.
 * Will be replaced by verified Keycloak/Gateway identity in production.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class WaitingListRequest {

    @NotBlank(message = "User identifier is required")
    @Size(max = 64, message = "User identifier must not exceed 64 characters")
    private String userId;
}
