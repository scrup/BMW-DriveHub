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
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tn.esprit.eventservice.dto.ErrorResponse;
import tn.esprit.eventservice.dto.EventResponse;
import tn.esprit.eventservice.dto.PageResponse;
import tn.esprit.eventservice.dto.WaitingListEntryResponse;
import tn.esprit.eventservice.enums.WaitingListStatus;
import tn.esprit.eventservice.exception.BusinessException;
import tn.esprit.eventservice.service.IWaitingListService;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
@Tag(
        name = "Waiting List",
        description = "FIFO waiting list management with automatic timed offers and ticket issuance on confirmation"
)
public class WaitingListController {


    private final IWaitingListService waitingListService;

    @PostMapping("/api/v1/events/{eventId}/waiting-list")
    @Operation(
            summary = "Join an event's waiting list",
            description = "Allowed only for FULL events that have not yet started. Re-joining after CANCELLED or EXPIRED places the user at the back of the FIFO queue. "

    )
    @ApiResponses({
            @ApiResponse(
                    responseCode = "201",
                    description = "Joined waiting list",
                    content = @Content(schema = @Schema(implementation = WaitingListEntryResponse.class))
            ),
            @ApiResponse(responseCode = "400", description = "Invalid payload or UUID", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Event not found", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Event not full, already started/completed, already registered, or already waiting", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<WaitingListEntryResponse> joinWaitingList(
            @Parameter(description = "Event UUID", required = true)
            @PathVariable UUID eventId,
            @Parameter(hidden = true) @CurrentSubject String userId
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(waitingListService.joinWaitingList(eventId, userId));
    }

    @DeleteMapping("/api/v1/events/{eventId}/waiting-list/me")
    @Operation(
            summary = "Leave an event's waiting list",
            description = "If the user held an active OFFERED spot, it is immediately offered to the next FIFO client. "

    )
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Left waiting list successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid UUID or userId", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Event or waiting list entry not found", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Entry is inactive or already confirmed", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<Void> leaveWaitingList(
            @Parameter(description = "Event UUID", required = true)
            @PathVariable UUID eventId,
            @Parameter(hidden = true) @CurrentSubject String userId
    ) {
        waitingListService.leaveWaitingList(eventId, userId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/api/v1/events/{eventId}/waiting-list/me")
    @Operation(
            summary = "Get current user's waiting list position and status for an event",
            description = "Uses the authenticated participant."
    )
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "Waiting list entry retrieved",
                    content = @Content(schema = @Schema(implementation = WaitingListEntryResponse.class))
            ),
            @ApiResponse(responseCode = "400", description = "Invalid UUID or userId", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Event or waiting list entry not found", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<WaitingListEntryResponse> getMyWaitingListEntry(
            @Parameter(description = "Event UUID", required = true)
            @PathVariable UUID eventId,
            @Parameter(hidden = true) @CurrentSubject String userId
    ) {
        return ResponseEntity.ok(waitingListService.getMyWaitingListEntry(eventId, userId));
    }

    @GetMapping("/api/v1/waiting-list/me")
    @Operation(
            summary = "List all waiting list entries for the current user",
            description = "Uses the authenticated participant."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "List of waiting list entries"),
            @ApiResponse(responseCode = "400", description = "Invalid request parameters", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<List<WaitingListEntryResponse>> getMyWaitingLists(
            @Parameter(hidden = true) @CurrentSubject String userId
    ) {
        return ResponseEntity.ok(waitingListService.getMyWaitingLists(userId));
    }

    @PostMapping("/api/v1/events/{eventId}/waiting-list/accept")
    @Operation(
            summary = "Accept a waiting list spot offer",
            description = "Confirms or reactivates the registration and automatically issues or renews the ticket in the same transaction. "
                    + "Refused if the offer expired or the event has started."
    )
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "Offer accepted and registration confirmed",
                    content = @Content(schema = @Schema(implementation = EventResponse.class))
            ),
            @ApiResponse(responseCode = "400", description = "Invalid payload or UUID", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Event or waiting list entry not found", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "No active offer, offer expired, event started/completed, or capacity conflict", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<EventResponse> acceptOffer(
            @Parameter(description = "Event UUID", required = true)
            @PathVariable UUID eventId,
            @Parameter(hidden = true) @CurrentSubject String userId
    ) {
        return ResponseEntity.ok(waitingListService.acceptOffer(eventId, userId));
    }

    @PostMapping("/api/v1/events/{eventId}/waiting-list/decline")
    @Operation(
            summary = "Decline a waiting list spot offer",
            description = "Cancels the offer and immediately allocates the freed spot to the next FIFO client (or reopens the event if queue is empty)."
    )
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "Offer declined and next client notified/allocated",
                    content = @Content(schema = @Schema(implementation = WaitingListEntryResponse.class))
            ),
            @ApiResponse(responseCode = "400", description = "Invalid payload or UUID", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Event or waiting list entry not found", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "No active offer to decline", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<WaitingListEntryResponse> declineOffer(
            @Parameter(description = "Event UUID", required = true)
            @PathVariable UUID eventId,
            @Parameter(hidden = true) @CurrentSubject String userId
    ) {
        return ResponseEntity.ok(waitingListService.declineOffer(eventId, userId));
    }

    @GetMapping("/api/v1/events/{eventId}/waiting-list")
    @Operation(
            summary = "Administrative paginated waiting list for an event",
            description = "Ordered FIFO (joinedAt ASC, id ASC). Supports status=ALL as no filter. "

    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Paginated waiting list entries"),
            @ApiResponse(responseCode = "400", description = "Invalid UUID, status filter, or pagination", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Event not found", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<PageResponse<WaitingListEntryResponse>> getEventWaitingList(
            @Parameter(description = "Event UUID", required = true)
            @PathVariable UUID eventId,
            @Parameter(description = "WaitingListStatus value or 'ALL'")
            @RequestParam(required = false) String status,
            @Parameter(description = "1-based page number (default: 1)")
            @RequestParam(defaultValue = "1") int page,
            @Parameter(description = "Page size between 1 and 100 (default: 10)")
            @RequestParam(defaultValue = "10") int pageSize
    ) {
        WaitingListStatus parsedStatus = parseStatusFilter(status);
        return ResponseEntity.ok(waitingListService.getEventWaitingList(eventId, parsedStatus, page, pageSize));
    }

    private WaitingListStatus parseStatusFilter(String rawStatus) {
        if (rawStatus == null || rawStatus.isBlank() || "ALL".equalsIgnoreCase(rawStatus.trim())) {
            return null;
        }
        try {
            return WaitingListStatus.valueOf(rawStatus.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new BusinessException(
                    "INVALID_PARAMETER",
                    "Invalid value for parameter 'status'. Allowed values: ALL, WAITING, OFFERED, CONFIRMED, EXPIRED, CANCELLED."
            );
        }
    }
}
