package tn.esprit.eventservice.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/**
 * Ticket response DTO.
 * <p>
 * Security note: {@code ticketCode} is sensitive check-in data and must only be
 * exposed to the owning user or an authorized administrator in the future security layer.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TicketResponse {

    private UUID id;
    private UUID registrationId;
    private UUID eventId;
    private String ticketCode;

    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Instant issuedAt;

    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Instant checkInDate;

    private Boolean used;
}
