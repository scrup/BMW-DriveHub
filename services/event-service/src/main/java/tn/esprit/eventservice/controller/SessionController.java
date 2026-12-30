package tn.esprit.eventservice.controller;

import tn.esprit.eventservice.config.CurrentSubject;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tn.esprit.eventservice.dto.ErrorResponse;
import tn.esprit.eventservice.dto.EventSessionRequest;
import tn.esprit.eventservice.dto.EventSessionResponse;
import tn.esprit.eventservice.dto.PageResponse;
import tn.esprit.eventservice.dto.SessionBookingResponse;
import tn.esprit.eventservice.enums.SessionBookingStatus;
import tn.esprit.eventservice.service.IEventSessionService;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@Tag(name = "Event Sessions & Program", description = "Session management and participant program booking endpoints")
public class SessionController {

    private final IEventSessionService eventSessionService;

    @Operation(
            summary = "Create an event session (ADMIN)",
            description = "Creates a new session inside an event after validating hours, capacity, and venue conflicts."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Session created",
                    content = @Content(schema = @Schema(implementation = EventSessionResponse.class))),
            @ApiResponse(responseCode = "400", description = "Validation or schedule/capacity error",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Event not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Venue/time conflict or invalid event lifecycle state",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PostMapping("/events/{eventId}/sessions")
    public ResponseEntity<EventSessionResponse> createSession(
            @PathVariable UUID eventId,
            @Valid @RequestBody EventSessionRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(eventSessionService.createSession(eventId, request));
    }

    @Operation(
            summary = "Update an event session (ADMIN)",
            description = "Updates a scheduled session while preserving confirmed booking capacity constraints."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Session updated",
                    content = @Content(schema = @Schema(implementation = EventSessionResponse.class))),
            @ApiResponse(responseCode = "400", description = "Validation or schedule/capacity error",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Session not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Conflict with bookings, location, or lifecycle state",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PutMapping("/sessions/{sessionId}")
    public ResponseEntity<EventSessionResponse> updateSession(
            @PathVariable UUID sessionId,
            @Valid @RequestBody EventSessionRequest request
    ) {
        return ResponseEntity.ok(eventSessionService.updateSession(sessionId, request));
    }

    @Operation(
            summary = "Delete an event session (ADMIN)",
            description = "Deletes a session only if it has no booking history."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Session deleted"),
            @ApiResponse(responseCode = "404", description = "Session not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Session has booking history",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @DeleteMapping("/sessions/{sessionId}")
    public ResponseEntity<Void> deleteSession(@PathVariable UUID sessionId) {
        eventSessionService.deleteSession(sessionId);
        return ResponseEntity.noContent().build();
    }

    @Operation(
            summary = "Cancel an event session (ADMIN)",
            description = "Cancels a session before it starts and cancels its active bookings while preserving history."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Session cancelled",
                    content = @Content(schema = @Schema(implementation = EventSessionResponse.class))),
            @ApiResponse(responseCode = "404", description = "Session not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Session already cancelled or started",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PostMapping("/sessions/{sessionId}/cancel")
    public ResponseEntity<EventSessionResponse> cancelSession(@PathVariable UUID sessionId) {
        return ResponseEntity.ok(eventSessionService.cancelSession(sessionId));
    }

    @Operation(
            summary = "List session bookings (ADMIN)",
            description = "Returns paginated bookings for a session, optionally filtered by status."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Bookings returned"),
            @ApiResponse(responseCode = "400", description = "Invalid pagination parameters",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Session not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @GetMapping("/sessions/{sessionId}/bookings")
    public ResponseEntity<PageResponse<SessionBookingResponse>> getSessionBookings(
            @PathVariable UUID sessionId,
            @RequestParam(required = false) SessionBookingStatus status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize
    ) {
        return ResponseEntity.ok(eventSessionService.getSessionBookings(sessionId, status, page, pageSize));
    }

    @Operation(
            summary = "List sessions of an event",
            description = "Returns all sessions of an event sorted by start time, including availability and user booking status."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Sessions returned"),
            @ApiResponse(responseCode = "404", description = "Event not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @GetMapping("/events/{eventId}/sessions")
    public ResponseEntity<List<EventSessionResponse>> getEventSessions(
            @PathVariable UUID eventId,
            @Parameter(hidden = true) @CurrentSubject String userId
    ) {
        return ResponseEntity.ok(eventSessionService.getEventSessions(eventId, userId));
    }

    @Operation(
            summary = "Get session details",
            description = "Returns session details, effective status, availability, and current user booking status."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Session returned",
                    content = @Content(schema = @Schema(implementation = EventSessionResponse.class))),
            @ApiResponse(responseCode = "404", description = "Session not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @GetMapping("/sessions/{sessionId}")
    public ResponseEntity<EventSessionResponse> getSessionById(
            @PathVariable UUID sessionId,
            @Parameter(hidden = true) @CurrentSubject String userId
    ) {
        return ResponseEntity.ok(eventSessionService.getSessionById(sessionId, userId));
    }

    @Operation(
            summary = "Book a session (CUSTOMER)",
            description = "Books a seat in a session for a participant with a confirmed registration to the main event."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Session booked",
                    content = @Content(schema = @Schema(implementation = EventSessionResponse.class))),
            @ApiResponse(responseCode = "400", description = "Booking not required or invalid userId",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Session not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Missing registration, full capacity, duplicate, or time overlap",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PostMapping("/sessions/{sessionId}/book")
    public ResponseEntity<EventSessionResponse> bookSession(
            @PathVariable UUID sessionId,
            @Parameter(hidden = true) @CurrentSubject String userId
    ) {
        return ResponseEntity.ok(eventSessionService.bookSession(sessionId, userId));
    }

    @Operation(
            summary = "Cancel a session booking (CUSTOMER)",
            description = "Cancels a participant's session booking before the session starts."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Session booking cancelled",
                    content = @Content(schema = @Schema(implementation = EventSessionResponse.class))),
            @ApiResponse(responseCode = "404", description = "Session or booking not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Cancellation not allowed",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PostMapping("/sessions/{sessionId}/unbook")
    public ResponseEntity<EventSessionResponse> unbookSession(
            @PathVariable UUID sessionId,
            @Parameter(hidden = true) @CurrentSubject String userId
    ) {
        return ResponseEntity.ok(eventSessionService.unbookSession(sessionId, userId));
    }

    @Operation(
            summary = "Get my event program (CUSTOMER)",
            description = "Returns the current participant's confirmed session bookings for an event sorted by start time."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Event program returned"),
            @ApiResponse(responseCode = "400", description = "Invalid request parameters",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Event not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @GetMapping("/events/{eventId}/sessions/me")
    public ResponseEntity<List<SessionBookingResponse>> getMyEventProgram(
            @PathVariable UUID eventId,
            @Parameter(hidden = true) @CurrentSubject String userId
    ) {
        return ResponseEntity.ok(eventSessionService.getMyEventProgram(eventId, userId));
    }

    @Operation(
            summary = "Get all my session bookings (CUSTOMER)",
            description = "Returns all confirmed session bookings for the current participant across events."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Session bookings returned"),
            @ApiResponse(responseCode = "400", description = "Invalid request parameters",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @GetMapping("/session-bookings/me")
    public ResponseEntity<List<SessionBookingResponse>> getMySessionBookings(
            @Parameter(hidden = true) @CurrentSubject String userId
    ) {
        return ResponseEntity.ok(eventSessionService.getMySessionBookings(userId));
    }
}
