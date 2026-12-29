package tn.esprit.eventservice.service;

import tn.esprit.eventservice.dto.CheckInRequest;
import tn.esprit.eventservice.dto.CheckInResponse;
import tn.esprit.eventservice.dto.TicketResponse;
import tn.esprit.eventservice.entity.Registration;
import tn.esprit.eventservice.entity.Ticket;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface ITicketService {

    Ticket issueOrRenewTicket(Registration registration, Instant issuedAt);

    TicketResponse getMyTicketForEvent(UUID eventId, String userId);

    List<TicketResponse> getMyActiveTickets(String userId);

    byte[] generateQrCode(UUID ticketId, String userId);

    CheckInResponse checkIn(UUID eventId, CheckInRequest request);
}
