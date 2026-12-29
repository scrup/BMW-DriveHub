package tn.esprit.eventservice.service;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.client.j2se.MatrixToImageConfig;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.eventservice.dto.CheckInRequest;
import tn.esprit.eventservice.dto.CheckInResponse;
import tn.esprit.eventservice.dto.TicketResponse;
import tn.esprit.eventservice.entity.Event;
import tn.esprit.eventservice.entity.Registration;
import tn.esprit.eventservice.entity.Ticket;
import tn.esprit.eventservice.enums.EventStatus;
import tn.esprit.eventservice.enums.RegistrationStatus;
import tn.esprit.eventservice.exception.BusinessException;
import tn.esprit.eventservice.exception.ConflictException;
import tn.esprit.eventservice.exception.ResourceNotFoundException;
import tn.esprit.eventservice.mapper.TicketMapper;
import tn.esprit.eventservice.repository.EventRepository;
import tn.esprit.eventservice.repository.RegistrationRepository;
import tn.esprit.eventservice.repository.TicketRepository;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Base64;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class TicketServiceImpl implements ITicketService {

    private static final int QR_CODE_SIZE = 720;
    private static final MatrixToImageConfig QR_IMAGE_CONFIG = new MatrixToImageConfig(0xFF000000, 0xFFFFFFFF);
    private static final int TICKET_CODE_RANDOM_BYTES = 24;
    private static final int MAX_CODE_GENERATION_ATTEMPTS = 5;
    private static final int MAX_USER_ID_LENGTH = 64;
    private static final int MAX_TICKET_CODE_LENGTH = 64;
    private static final Pattern TIME_RANGE_PATTERN =
            Pattern.compile("^([01]\\d|2[0-3]):([0-5]\\d)\\s*[–-]\\s*([01]\\d|2[0-3]):([0-5]\\d)$");
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final EventRepository eventRepository;
    private final RegistrationRepository registrationRepository;
    private final TicketRepository ticketRepository;
    private final TicketMapper ticketMapper;

    @Value("${event.timezone:Africa/Tunis}")
    private String timezone = "Africa/Tunis";

    // Overridable in unit tests for deterministic date/time assertions.
    private Clock clock;

    @Override
    @Transactional
    public Ticket issueOrRenewTicket(Registration registration, Instant issuedAt) {
        Objects.requireNonNull(registration, "Registration must not be null");
        if (registration.getId() == null) {
            throw new BusinessException("INVALID_REGISTRATION", "Registration must be persisted before issuing a ticket.");
        }
        Instant effectiveIssuedAt = issuedAt != null ? issuedAt : currentDateTime().toInstant();

        Optional<Ticket> existingOpt = ticketRepository.findByRegistrationId(registration.getId());
        if (existingOpt.isPresent()) {
            Ticket existing = existingOpt.get();
            if (Boolean.TRUE.equals(existing.getUsed())) {
                throw new ConflictException(
                        "TICKET_ALREADY_USED",
                        "A used ticket cannot be reactivated or renewed."
                );
            }
            existing.setTicketCode(generateUniqueTicketCode());
            existing.setIssuedAt(effectiveIssuedAt);
            existing.setCheckInDate(null);
            existing.setUsed(Boolean.FALSE);
            return ticketRepository.saveAndFlush(existing);
        }

        Ticket ticket = Ticket.builder()
                .registration(registration)
                .ticketCode(generateUniqueTicketCode())
                .issuedAt(effectiveIssuedAt)
                .checkInDate(null)
                .used(Boolean.FALSE)
                .build();
        return ticketRepository.saveAndFlush(ticket);
    }

    @Override
    @Transactional(readOnly = true)
    public TicketResponse getMyTicketForEvent(UUID eventId, String userId) {
        String normalizedUserId = normalizeUserId(userId);
        if (!eventRepository.existsById(eventId)) {
            throw eventNotFound(eventId);
        }

        Registration registration = registrationRepository.findByEventIdAndUserId(eventId, normalizedUserId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "REGISTRATION_NOT_FOUND",
                        "No registration found for this user and event."
                ));

        if (registration.getStatus() != RegistrationStatus.CONFIRMED) {
            throw new ConflictException(
                    "REGISTRATION_CANCELLED",
                    "No active ticket is available for a cancelled registration."
            );
        }

        Ticket ticket = ticketRepository.findByRegistrationId(registration.getId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "TICKET_NOT_FOUND",
                        "No ticket found for this registration."
                ));

        return ticketMapper.toResponse(ticket);
    }

    @Override
    @Transactional(readOnly = true)
    public List<TicketResponse> getMyActiveTickets(String userId) {
        String normalizedUserId = normalizeUserId(userId);
        return registrationRepository.findByUserId(normalizedUserId).stream()
                .filter(reg -> reg.getStatus() == RegistrationStatus.CONFIRMED)
                .map(reg -> ticketRepository.findByRegistrationId(reg.getId()))
                .flatMap(Optional::stream)
                .sorted(Comparator.comparing(Ticket::getIssuedAt, Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(Ticket::getId, Comparator.nullsLast(Comparator.naturalOrder())))
                .map(ticketMapper::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] generateQrCode(UUID ticketId, String userId) {
        String normalizedUserId = normalizeUserId(userId);
        Ticket ticket = ticketRepository.findById(ticketId)
                .orElseThrow(() -> new ResourceNotFoundException("TICKET_NOT_FOUND", "Ticket not found: " + ticketId));

        Registration registration = ticket.getRegistration();
        if (registration == null || !Objects.equals(registration.getUserId(), normalizedUserId)) {
            throw new ConflictException(
                    "TICKET_OWNERSHIP_MISMATCH",
                    "This ticket does not belong to the specified user."
            );
        }
        if (registration.getStatus() != RegistrationStatus.CONFIRMED) {
            throw new ConflictException(
                    "TICKET_NOT_ACTIVE",
                    "QR code is not available for a cancelled registration."
            );
        }

        return encodeQrPng(ticket.getTicketCode());
    }

    @Override
    @Transactional
    public CheckInResponse checkIn(UUID eventId, CheckInRequest request) {
        if (request == null) {
            throw new BusinessException("INVALID_REQUEST", "Check-in request body is required.");
        }
        String normalizedCode = normalizeTicketCode(request.getTicketCode());

        // Strict lock order: Event FIRST, then Ticket (matches RegistrationServiceImpl to avoid deadlocks).
        Event event = eventRepository.findByIdForUpdate(eventId)
                .orElseThrow(() -> eventNotFound(eventId));

        if (event.getStatus() == EventStatus.CANCELLED) {
            throw new ConflictException(
                    "EVENT_CANCELLED",
                    "Check-in is not allowed because this event has been cancelled."
            );
        }
        if (event.getStatus() == EventStatus.POSTPONED) {
            throw new ConflictException(
                    "EVENT_POSTPONED",
                    "Check-in is suspended while this event is postponed."
            );
        }

        Ticket ticket = ticketRepository.findByTicketCodeForUpdate(normalizedCode)
                .orElseThrow(() -> new ResourceNotFoundException("TICKET_NOT_FOUND", "Invalid ticket code."));

        Registration registration = ticket.getRegistration();
        if (registration == null || registration.getEvent() == null
                || !Objects.equals(registration.getEvent().getId(), eventId)) {
            throw new BusinessException(
                    "TICKET_EVENT_MISMATCH",
                    "This ticket does not belong to the specified event."
            );
        }

        if (registration.getStatus() != RegistrationStatus.CONFIRMED) {
            throw new ConflictException(
                    "REGISTRATION_CANCELLED",
                    "Cannot check in a ticket whose registration is cancelled."
            );
        }

        if (Boolean.TRUE.equals(ticket.getUsed())) {
            throw new ConflictException(
                    "TICKET_ALREADY_USED",
                    "This ticket has already been checked in."
            );
        }

        ZonedDateTime now = currentDateTime();
        validateCheckInWindow(event, now);

        ticket.setUsed(Boolean.TRUE);
        ticket.setCheckInDate(now.toInstant());
        Ticket saved = ticketRepository.saveAndFlush(ticket);

        return CheckInResponse.builder()
                .success(true)
                .message("Check-in successful.")
                .ticket(ticketMapper.toResponse(saved))
                .build();
    }

    private void validateCheckInWindow(Event event, ZonedDateTime now) {
        if (event.getStatus() == EventStatus.CANCELLED) {
            throw new ConflictException(
                    "EVENT_CANCELLED",
                    "Check-in is not allowed because this event has been cancelled."
            );
        }
        if (event.getStatus() == EventStatus.POSTPONED) {
            throw new ConflictException(
                    "EVENT_POSTPONED",
                    "Check-in is suspended while this event is postponed."
            );
        }
        if (event.getStatus() == EventStatus.COMPLETED) {
            throw new ConflictException(
                    "CHECK_IN_WINDOW_CLOSED",
                    "Check-in is closed because this event is completed."
            );
        }

        LocalDate today = now.toLocalDate();
        if (event.getDate() == null || event.getTimeRange() == null) {
            throw new ConflictException(
                    "CHECK_IN_WINDOW_CLOSED",
                    "Event schedule is unavailable for check-in validation."
            );
        }

        if (event.getDate().isBefore(today)) {
            throw new ConflictException(
                    "CHECK_IN_WINDOW_CLOSED",
                    "Check-in is closed because this event has already ended."
            );
        }
        if (event.getDate().isAfter(today)) {
            throw new ConflictException(
                    "CHECK_IN_NOT_OPEN",
                    "Check-in is only allowed during the event hours."
            );
        }

        Matcher matcher = TIME_RANGE_PATTERN.matcher(event.getTimeRange().trim());
        if (!matcher.matches()) {
            throw new ConflictException(
                    "CHECK_IN_WINDOW_CLOSED",
                    "Event schedule format is invalid for check-in validation."
            );
        }

        LocalTime startTime = LocalTime.of(Integer.parseInt(matcher.group(1)), Integer.parseInt(matcher.group(2)));
        LocalTime endTime = LocalTime.of(Integer.parseInt(matcher.group(3)), Integer.parseInt(matcher.group(4)));
        LocalTime currentTime = now.toLocalTime();

        if (currentTime.isBefore(startTime)) {
            throw new ConflictException(
                    "CHECK_IN_NOT_OPEN",
                    "Check-in is only allowed during the event hours."
            );
        }
        if (currentTime.isAfter(endTime)) {
            throw new ConflictException(
                    "CHECK_IN_WINDOW_CLOSED",
                    "Check-in is closed because this event has already ended."
            );
        }
    }

    private String generateUniqueTicketCode() {
        for (int attempt = 0; attempt < MAX_CODE_GENERATION_ATTEMPTS; attempt++) {
            byte[] randomBytes = new byte[TICKET_CODE_RANDOM_BYTES];
            SECURE_RANDOM.nextBytes(randomBytes);
            String candidate = "TKT-" + Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);
            if (!ticketRepository.existsByTicketCode(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("Unable to generate a unique ticket code.");
    }

    private byte[] encodeQrPng(String opaqueCode) {
        try {
            Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
            hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.Q);
            hints.put(EncodeHintType.MARGIN, 5);

            QRCodeWriter writer = new QRCodeWriter();
            BitMatrix bitMatrix = writer.encode(opaqueCode, BarcodeFormat.QR_CODE, QR_CODE_SIZE, QR_CODE_SIZE, hints);

            ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
            MatrixToImageWriter.writeToStream(bitMatrix, "PNG", outputStream, QR_IMAGE_CONFIG);
            return outputStream.toByteArray();
        } catch (WriterException | IOException ex) {
            throw new IllegalStateException("Failed to generate QR code image.", ex);
        }
    }

    private String normalizeUserId(String userId) {
        if (userId == null || userId.trim().isEmpty()) {
            throw new BusinessException("INVALID_USER_ID", "User identifier is required.");
        }
        String trimmed = userId.trim();
        if (trimmed.length() > MAX_USER_ID_LENGTH) {
            throw new BusinessException(
                    "INVALID_USER_ID",
                    "User identifier must not exceed " + MAX_USER_ID_LENGTH + " characters."
            );
        }
        return trimmed;
    }

    private String normalizeTicketCode(String ticketCode) {
        if (ticketCode == null || ticketCode.trim().isEmpty()) {
            throw new BusinessException("INVALID_TICKET_CODE", "Ticket code is required.");
        }
        String trimmed = ticketCode.trim();
        if (trimmed.length() > MAX_TICKET_CODE_LENGTH) {
            throw new BusinessException(
                    "INVALID_TICKET_CODE",
                    "Ticket code must not exceed " + MAX_TICKET_CODE_LENGTH + " characters."
            );
        }
        return trimmed;
    }

    private ZonedDateTime currentDateTime() {
        ZoneId zoneId = ZoneId.of(timezone != null && !timezone.isBlank() ? timezone.trim() : "Africa/Tunis");
        Clock effectiveClock = this.clock != null ? this.clock : Clock.system(zoneId);
        return ZonedDateTime.now(effectiveClock).withZoneSameInstant(zoneId);
    }

    private ResourceNotFoundException eventNotFound(UUID id) {
        return new ResourceNotFoundException("EVENT_NOT_FOUND", "Event not found: " + id);
    }

    void setClock(Clock clock) {
        this.clock = clock;
    }
}
