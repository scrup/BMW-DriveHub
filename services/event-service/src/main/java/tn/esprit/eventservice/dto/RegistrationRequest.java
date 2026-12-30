package tn.esprit.eventservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Temporary request DTO matching the existing frontend payload ({@code { userId }}).
 * <p>
 * Security note: in production behind Keycloak and the API Gateway, the authenticated
 * user identity must come from the verified token/trusted gateway header rather than
 * an unverified {@code userId} sent by the client.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RegistrationRequest {

    @NotBlank(message = "User identifier is required")
    @Size(max = 64, message = "User identifier must not exceed 64 characters")
    private String userId;
}
