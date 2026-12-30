package tn.esprit.eventservice.controller;

import tn.esprit.eventservice.config.CurrentSubject;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tn.esprit.eventservice.dto.ErrorResponse;
import tn.esprit.eventservice.dto.EventHistoryResponse;
import tn.esprit.eventservice.dto.EventImpactResponse;
import tn.esprit.eventservice.dto.EventLifecycleRequest;
import tn.esprit.eventservice.dto.EventResponse;
import tn.esprit.eventservice.dto.RescheduleEventRequest;
import tn.esprit.eventservice.service.IEventLifecycleService;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/events/{eventId}")
@RequiredArgsConstructor
@Tag(
        name = "Event Lifecycle",
        description = "Administrative lifecycle operations: cancel, postpone, reschedule, history, and impact analysis"
)
public class EventLifecycleController {

    private static final String CANCEL_EXAMPLE = """
            {
              "reason": "Severe weather warning at the circuit venue."
            }
            """;

    private static final String POSTPONE_EXAMPLE = """
            {
              "reason": "Venue maintenance extended by one week."
            }
            """;

    private static final String RESCHEDULE_EXAMPLE = """
            {
              "newDate": "2027-04-15",
              "newTimeRange": "10:00 – 17:00",
              "reason": "New confirmed date with BMW Welt management.",
              "targetStatus": "REGISTRATION_OPEN"
            }
            """;

    private final IEventLifecycleService eventLifecycleService;

    @PostMapping("/cancel")
    @Operation(
            summary = "Cancel an event",
            description = "Marks event CANCELLED, cancels all CONFIRMED registrations (invalidating tickets automatically), cancels WAITING/OFFERED entries, and records EventHistory. "
                    + "Allowed only before event start."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Event cancelled", content = @Content(schema = @Schema(implementation = EventResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid payload or missing reason", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Event not found", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Event already cancelled, started, or completed", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<EventResponse> cancelEvent(
            @Parameter(description = "Event UUID", required = true)
            @PathVariable UUID eventId,
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    required = true,
                    content = @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = EventLifecycleRequest.class),
                            examples = @ExampleObject(name = "CancelEvent", value = CANCEL_EXAMPLE)
                    )
            )
            @Valid @RequestBody EventLifecycleRequest request,
            @Parameter(hidden = true) @CurrentSubject String performedBy
    ) {
        request.setPerformedBy(performedBy);
        return ResponseEntity.ok(eventLifecycleService.cancelEvent(eventId, request));
    }

    @PostMapping("/postpone")
    @Operation(
            summary = "Postpone an event",
            description = "Marks event POSTPONED, preserves registrations and tickets, suspends registrations/offers/check-in, and returns active OFFERED entries back to WAITING keeping their FIFO joinedAt priority. "

    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Event postponed", content = @Content(schema = @Schema(implementation = EventResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid payload or missing reason", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Event not found", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Event already postponed, cancelled, started, or completed", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<EventResponse> postponeEvent(
            @Parameter(description = "Event UUID", required = true)
            @PathVariable UUID eventId,
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    required = true,
                    content = @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = EventLifecycleRequest.class),
                            examples = @ExampleObject(name = "PostponeEvent", value = POSTPONE_EXAMPLE)
                    )
            )
            @Valid @RequestBody EventLifecycleRequest request,
            @Parameter(hidden = true) @CurrentSubject String performedBy
    ) {
        request.setPerformedBy(performedBy);
        return ResponseEntity.ok(eventLifecycleService.postponeEvent(eventId, request));
    }

    @PostMapping("/reschedule")
    @Operation(
            summary = "Reschedule a postponed event",
            description = "Updates date and hours of a POSTPONED event, restores REGISTRATION_OPEN/UPCOMING/FULL, relaunches FIFO waiting list allocation if reopening, and logs previous/new schedule in EventHistory. "

    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Event rescheduled", content = @Content(schema = @Schema(implementation = EventResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid payload, past date/time, or invalid targetStatus", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Event not found", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Event is cancelled or not postponed", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<EventResponse> rescheduleEvent(
            @Parameter(description = "Event UUID", required = true)
            @PathVariable UUID eventId,
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    required = true,
                    content = @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = RescheduleEventRequest.class),
                            examples = @ExampleObject(name = "RescheduleEvent", value = RESCHEDULE_EXAMPLE)
                    )
            )
            @Valid @RequestBody RescheduleEventRequest request,
            @Parameter(hidden = true) @CurrentSubject String performedBy
    ) {
        request.setPerformedBy(performedBy);
        return ResponseEntity.ok(eventLifecycleService.rescheduleEvent(eventId, request));
    }

    @GetMapping("/history")
    @Operation(
            summary = "Get lifecycle history for an event",
            description = "Returns chronological history (newest first) of CANCELLED, POSTPONED, and RESCHEDULED actions. "

    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Event lifecycle history"),
            @ApiResponse(responseCode = "400", description = "Invalid UUID", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Event not found", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<List<EventHistoryResponse>> getEventHistory(
            @Parameter(description = "Event UUID", required = true)
            @PathVariable UUID eventId
    ) {
        return ResponseEntity.ok(eventLifecycleService.getEventHistory(eventId));
    }

    @GetMapping("/impact")
    @Operation(
            summary = "Analyze impact before cancelling or postponing an event",
            description = "Returns counts of confirmed registrations, active/used tickets, and waiting/offered entries. "

    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Event impact summary", content = @Content(schema = @Schema(implementation = EventImpactResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid UUID", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Event not found", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<EventImpactResponse> getEventImpact(
            @Parameter(description = "Event UUID", required = true)
            @PathVariable UUID eventId
    ) {
        return ResponseEntity.ok(eventLifecycleService.getEventImpact(eventId));
    }
}
