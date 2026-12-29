package tn.esprit.eventservice.controller;

import tn.esprit.eventservice.config.CurrentSubject;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tn.esprit.eventservice.dto.ErrorResponse;
import tn.esprit.eventservice.dto.EventResponse;
import tn.esprit.eventservice.dto.PageResponse;
import tn.esprit.eventservice.dto.RegistrationResponse;
import tn.esprit.eventservice.enums.RegistrationStatus;
import tn.esprit.eventservice.exception.BusinessException;
import tn.esprit.eventservice.service.IRegistrationService;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
@Tag(
        name = "Registrations",
        description = "Event registration, cancellation, participant listing, and user registration endpoints"
)
public class RegistrationController {


    private final IRegistrationService registrationService;

    @PostMapping("/api/v1/events/{id}/register")
    @Operation(
            summary = "Register a user for an event",
            description = "Matches the frontend contract returning EventResponse (with only the caller's userId in registeredUserIds). "

    )
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "Registration confirmed (or cancelled registration reactivated)",
                    content = @Content(schema = @Schema(implementation = EventResponse.class))
            ),
            @ApiResponse(
                    responseCode = "400",
                    description = "Invalid UUID or request payload",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))
            ),
            @ApiResponse(
                    responseCode = "404",
                    description = "Event not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))
            ),
            @ApiResponse(
                    responseCode = "409",
                    description = "Already registered, event full, not open, already started, or completed",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))
            )
    })
    public ResponseEntity<EventResponse> register(
            @Parameter(description = "Event UUID", required = true)
            @PathVariable UUID id,
            @Parameter(hidden = true) @CurrentSubject String userId
    ) {
        return ResponseEntity.ok(registrationService.register(id, userId));
    }

    @PostMapping("/api/v1/events/{id}/unregister")
    @Operation(
            summary = "Cancel a user's registration for an event",
            description = "Marks the registration as CANCELLED without deleting history, reopens a FULL event before it starts, and returns EventResponse. "

    )
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "Registration cancelled successfully",
                    content = @Content(schema = @Schema(implementation = EventResponse.class))
            ),
            @ApiResponse(
                    responseCode = "400",
                    description = "Invalid UUID or request payload",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))
            ),
            @ApiResponse(
                    responseCode = "404",
                    description = "Event or registration not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))
            ),
            @ApiResponse(
                    responseCode = "409",
                    description = "Already cancelled, event already started/completed, or ticket already used",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))
            )
    })
    public ResponseEntity<EventResponse> unregister(
            @Parameter(description = "Event UUID", required = true)
            @PathVariable UUID id,
            @Parameter(hidden = true) @CurrentSubject String userId
    ) {
        return ResponseEntity.ok(registrationService.unregister(id, userId));
    }

    @GetMapping("/api/v1/events/{id}/registrations")
    @Operation(
            summary = "List event participants with pagination and status filter",
            description = "Returns paginated registrations for an event. Supports status=ALL as no filter. "

    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Paginated list of registrations"),
            @ApiResponse(
                    responseCode = "400",
                    description = "Invalid UUID, status filter, or pagination parameter",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))
            ),
            @ApiResponse(
                    responseCode = "404",
                    description = "Event not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))
            )
    })
    public ResponseEntity<PageResponse<RegistrationResponse>> getEventRegistrations(
            @Parameter(description = "Event UUID", required = true)
            @PathVariable UUID id,
            @Parameter(description = "RegistrationStatus value (CONFIRMED, CANCELLED) or 'ALL'")
            @RequestParam(required = false) String status,
            @Parameter(description = "1-based page number (default: 1)")
            @RequestParam(defaultValue = "1") int page,
            @Parameter(description = "Page size between 1 and 100 (default: 10)")
            @RequestParam(defaultValue = "10") int pageSize
    ) {
        RegistrationStatus parsedStatus = parseStatusFilter(status);
        return ResponseEntity.ok(registrationService.getEventRegistrations(id, parsedStatus, page, pageSize));
    }

    @GetMapping("/api/v1/registrations/me")
    @Operation(
            summary = "List registrations for the current user",
            description = "Will be replaced by the verified Keycloak/Gateway authenticated subject."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "List of user registrations"),
            @ApiResponse(
                    responseCode = "400",
                    description = "Invalid request parameters",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))
            )
    })
    public ResponseEntity<List<RegistrationResponse>> getMyRegistrations(
            @Parameter(hidden = true) @CurrentSubject String userId
    ) {
        return ResponseEntity.ok(registrationService.getUserRegistrations(userId));
    }

    private RegistrationStatus parseStatusFilter(String rawStatus) {
        if (rawStatus == null || rawStatus.isBlank() || "ALL".equalsIgnoreCase(rawStatus.trim())) {
            return null;
        }
        try {
            return RegistrationStatus.valueOf(rawStatus.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new BusinessException(
                    "INVALID_PARAMETER",
                    "Invalid value for parameter 'status'. Allowed values: ALL, CONFIRMED, CANCELLED."
            );
        }
    }
}
