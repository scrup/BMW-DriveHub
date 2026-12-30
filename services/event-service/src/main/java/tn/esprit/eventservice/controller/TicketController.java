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
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import tn.esprit.eventservice.dto.CheckInRequest;
import tn.esprit.eventservice.dto.CheckInResponse;
import tn.esprit.eventservice.dto.ErrorResponse;
import tn.esprit.eventservice.dto.TicketResponse;
import tn.esprit.eventservice.service.ITicketService;
import tn.esprit.eventservice.service.TicketPdfService;

import java.util.List;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
@Tag(
        name = "Tickets & Check-in",
        description = "Electronic tickets, PNG QR code generation, and event check-in validation"
)
public class TicketController {

    private static final String CHECK_IN_REQUEST_EXAMPLE = """
            {
              "ticketCode": "TKT-exampleOpaqueCodeWithoutPii"
            }
            """;

    private final ITicketService ticketService;
    private final TicketPdfService ticketPdfService;

    @GetMapping("/api/v1/events/{eventId}/tickets/me")
    @Operation(
            summary = "Get the current user's active ticket for an event",
            description = "Will be replaced by the verified Keycloak/Gateway authenticated subject."
    )
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "Ticket retrieved successfully",
                    content = @Content(schema = @Schema(implementation = TicketResponse.class))
            ),
            @ApiResponse(
                    responseCode = "400",
                    description = "Invalid UUID or userId",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))
            ),
            @ApiResponse(
                    responseCode = "404",
                    description = "Event, registration, or ticket not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))
            ),
            @ApiResponse(
                    responseCode = "409",
                    description = "Registration is cancelled",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))
            )
    })
    public ResponseEntity<TicketResponse> getMyTicketForEvent(
            @Parameter(description = "Event UUID", required = true)
            @PathVariable UUID eventId,
            @Parameter(hidden = true) @CurrentSubject String userId
    ) {
        return ResponseEntity.ok(ticketService.getMyTicketForEvent(eventId, userId));
    }

    @GetMapping("/api/v1/tickets/me")
    @Operation(
            summary = "List active tickets for the current user",
            description = "Returns tickets associated with CONFIRMED registrations only. "

    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "List of active tickets"),
            @ApiResponse(
                    responseCode = "400",
                    description = "Invalid request parameters",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))
            )
    })
    public ResponseEntity<List<TicketResponse>> getMyActiveTickets(
            @Parameter(hidden = true) @CurrentSubject String userId
    ) {
        return ResponseEntity.ok(ticketService.getMyActiveTickets(userId));
    }

    @GetMapping(value = "/api/v1/tickets/{ticketId}/qr-code", produces = MediaType.IMAGE_PNG_VALUE)
    @Operation(
            summary = "Generate a PNG QR code for an active ticket",
            description = "Generates a PNG QR code dynamically containing only the opaque ticketCode (no personal data, not stored in MariaDB). "
                    + "Verifies ownership using the authenticated participant."
    )
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "PNG QR code image",
                    content = @Content(mediaType = MediaType.IMAGE_PNG_VALUE)
            ),
            @ApiResponse(
                    responseCode = "400",
                    description = "Invalid UUID or userId",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))
            ),
            @ApiResponse(
                    responseCode = "404",
                    description = "Ticket not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))
            ),
            @ApiResponse(
                    responseCode = "409",
                    description = "Ticket does not belong to user or registration is cancelled",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))
            )
    })
    public ResponseEntity<byte[]> getTicketQrCode(
            @Parameter(description = "Ticket UUID", required = true)
            @PathVariable UUID ticketId,
            @Parameter(hidden = true) @CurrentSubject String userId
    ) {
        byte[] png = ticketService.generateQrCode(ticketId, userId);
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_PNG)
                .body(png);
    }

    @GetMapping(value = "/api/v1/tickets/{ticketId}/pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    @Operation(
            summary = "Download an electronic event ticket as a single-page A4 PDF",
            description = "Dynamically generates a BMW DriveHub A4 PDF in memory containing event details, ticket status (VALID or USED), and the current ZXing QR code. "
                    + "No personal data is invented and no PDF file is stored in MariaDB. Verifies ownership using the authenticated participant."
    )
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "PDF ticket downloaded successfully",
                    content = @Content(mediaType = MediaType.APPLICATION_PDF_VALUE)
            ),
            @ApiResponse(
                    responseCode = "400",
                    description = "Invalid UUID or userId",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))
            ),
            @ApiResponse(
                    responseCode = "404",
                    description = "Ticket not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))
            ),
            @ApiResponse(
                    responseCode = "409",
                    description = "Ticket does not belong to user or registration is cancelled",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))
            )
    })
    public ResponseEntity<byte[]> downloadTicketPdf(
            @Parameter(description = "Ticket UUID", required = true)
            @PathVariable UUID ticketId,
            @Parameter(hidden = true) @CurrentSubject String userId
    ) {
        TicketPdfService.TicketPdfDocument pdf = ticketPdfService.generateTicketPdf(ticketId, userId);
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(pdf.filename())
                .build();
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .body(pdf.content());
    }

    @PostMapping("/api/v1/events/{eventId}/check-in")
    @Operation(
            summary = "Validate a ticket and perform event check-in",
            description = "Locks Event then Ticket, verifies event match, CONFIRMED status, unused ticket, and event time window in event.timezone. "

    )
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "Check-in succeeded",
                    content = @Content(schema = @Schema(implementation = CheckInResponse.class))
            ),
            @ApiResponse(
                    responseCode = "400",
                    description = "Invalid payload or ticket does not belong to the specified event",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))
            ),
            @ApiResponse(
                    responseCode = "404",
                    description = "Event or ticket code not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))
            ),
            @ApiResponse(
                    responseCode = "409",
                    description = "Registration cancelled, ticket already used, or outside event check-in window",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))
            )
    })
    public ResponseEntity<CheckInResponse> checkIn(
            @Parameter(description = "Event UUID", required = true)
            @PathVariable UUID eventId,
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    required = true,
                    description = "Ticket code extracted from QR code scan",
                    content = @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = CheckInRequest.class),
                            examples = @ExampleObject(name = "TicketCheckIn", value = CHECK_IN_REQUEST_EXAMPLE)
                    )
            )
            @Valid @RequestBody CheckInRequest request
    ) {
        return ResponseEntity.ok(ticketService.checkIn(eventId, request));
    }
}
