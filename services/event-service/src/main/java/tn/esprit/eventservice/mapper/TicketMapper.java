package tn.esprit.eventservice.mapper;

import org.springframework.stereotype.Component;
import tn.esprit.eventservice.dto.TicketResponse;
import tn.esprit.eventservice.entity.Registration;
import tn.esprit.eventservice.entity.Ticket;

import java.util.Objects;
import java.util.UUID;

@Component
public class TicketMapper {

    public TicketResponse toResponse(Ticket ticket) {
        Objects.requireNonNull(ticket, "Ticket must not be null");

        Registration registration = ticket.getRegistration();
        UUID registrationId = registration != null ? registration.getId() : null;
        UUID eventId = (registration != null && registration.getEvent() != null)
                ? registration.getEvent().getId()
                : null;

        return TicketResponse.builder()
                .id(ticket.getId())
                .registrationId(registrationId)
                .eventId(eventId)
                .ticketCode(ticket.getTicketCode())
                .issuedAt(ticket.getIssuedAt())
                .checkInDate(ticket.getCheckInDate())
                .used(ticket.getUsed())
                .build();
    }
}
