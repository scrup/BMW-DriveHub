package tn.esprit.eventservice.service;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.eventservice.dto.EventResponse;
import tn.esprit.eventservice.dto.PageResponse;
import tn.esprit.eventservice.dto.RegistrationResponse;
import tn.esprit.eventservice.entity.Event;
import tn.esprit.eventservice.entity.Registration;
import tn.esprit.eventservice.entity.SessionBooking;
import tn.esprit.eventservice.entity.WaitingListEntry;
import tn.esprit.eventservice.enums.EventStatus;
import tn.esprit.eventservice.enums.NotificationType;
import tn.esprit.eventservice.enums.RegistrationStatus;
import tn.esprit.eventservice.enums.SessionBookingStatus;
import tn.esprit.eventservice.enums.WaitingListStatus;
import tn.esprit.eventservice.exception.BusinessException;
import tn.esprit.eventservice.exception.ConflictException;
import tn.esprit.eventservice.exception.ResourceNotFoundException;
import tn.esprit.eventservice.mapper.EventMapper;
import tn.esprit.eventservice.mapper.RegistrationMapper;
import tn.esprit.eventservice.repository.EventRepository;
import tn.esprit.eventservice.repository.RegistrationRepository;
import tn.esprit.eventservice.repository.SessionBookingRepository;
import tn.esprit.eventservice.repository.TicketRepository;
import tn.esprit.eventservice.repository.WaitingListRepository;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class RegistrationServiceImpl implements IRegistrationService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_USER_ID_LENGTH = 64;
    private static final Pattern TIME_RANGE_PATTERN =
            Pattern.compile("^([01]\\d|2[0-3]):([0-5]\\d)\\s*[–-]\\s*([01]\\d|2[0-3]):([0-5]\\d)$");
    private static final Sort DEFAULT_REGISTRATION_SORT =
            Sort.by(Sort.Direction.ASC, "registeredAt").and(Sort.by(Sort.Direction.ASC, "id"));

    private final EventRepository eventRepository;
    private final RegistrationRepository registrationRepository;
    private final TicketRepository ticketRepository;
    private final WaitingListRepository waitingListRepository;
    private final SessionBookingRepository sessionBookingRepository;
    private final ITicketService ticketService;
    private final WaitingListAllocator waitingListAllocator;
    private final EventMapper eventMapper;
    private final RegistrationMapper registrationMapper;
    private final ApplicationEventPublisher eventPublisher;

    @Value("${event.timezone:Africa/Tunis}")
    private String timezone = "Africa/Tunis";

    // Overridable in unit tests for deterministic date/time assertions.
    private Clock clock;

    @Override
    @Transactional
    public EventResponse register(UUID eventId, String userId) {
        String normalizedUserId = normalizeUserId(userId);
        Event event = eventRepository.findByIdForUpdate(eventId)
                .orElseThrow(() -> eventNotFound(eventId));

        ZonedDateTime now = currentDateTime();
        if (event.getStatus() == EventStatus.CANCELLED) {
            throw new ConflictException("EVENT_CANCELLED", "Cannot register for a cancelled event.");
        }
        if (event.getStatus() == EventStatus.POSTPONED) {
            throw new ConflictException("EVENT_POSTPONED", "Registrations are suspended while the event is postponed.");
        }

        // Expire stale offers and preserve FIFO allocation before evaluating availability.
        waitingListAllocator.expireAndAllocate(event, now);

        long confirmedCount = registrationRepository.countByEventIdAndStatus(eventId, RegistrationStatus.CONFIRMED);
        long activeOffers = waitingListAllocator.countActiveOffers(eventId, now.toInstant());
        EventStatus effectiveStatus = resolveEffectiveStatus(event, confirmedCount, activeOffers, now);

        if (effectiveStatus == EventStatus.COMPLETED || hasEventEnded(event, now)) {
            throw new ConflictException("EVENT_COMPLETED", "Cannot register for a completed event.");
        }
        if (hasEventStarted(event, now)) {
            throw new ConflictException("EVENT_ALREADY_STARTED", "Cannot register after the event has started.");
        }
        if (effectiveStatus == EventStatus.UPCOMING) {
            throw new ConflictException(
                    "REGISTRATION_NOT_OPEN",
                    "Registration is not yet open for this event."
            );
        }

        Optional<Registration> existingOpt = registrationRepository.findByEventIdAndUserId(eventId, normalizedUserId);
        if (existingOpt.isPresent() && existingOpt.get().getStatus() == RegistrationStatus.CONFIRMED) {
            throw new ConflictException("ALREADY_REGISTERED", "User is already registered for this event.");
        }

        Optional<WaitingListEntry> waitingEntryOpt = waitingListRepository.findByEventIdAndUserId(eventId, normalizedUserId);
        if (waitingEntryOpt.isPresent() && waitingEntryOpt.get().getStatus() == WaitingListStatus.OFFERED) {
            throw new ConflictException(
                    "OFFER_ALREADY_AVAILABLE",
                    "A spot has been offered to you from the waiting list; please accept it via the waiting list endpoint."
            );
        }

        if (confirmedCount + activeOffers >= event.getCapacity() || effectiveStatus == EventStatus.FULL) {
            throw new ConflictException("EVENT_FULL", "This BMW event has reached maximum guest capacity.");
        }

        Registration savedRegistration;
        if (existingOpt.isPresent()) {
            Registration cancelled = existingOpt.get();
            cancelled.setStatus(RegistrationStatus.CONFIRMED);
            cancelled.setRegisteredAt(now.toInstant());
            savedRegistration = registrationRepository.saveAndFlush(cancelled);
        } else {
            Registration registration = Registration.builder()
                    .event(event)
                    .userId(normalizedUserId)
                    .registeredAt(now.toInstant())
                    .status(RegistrationStatus.CONFIRMED)
                    .build();
            savedRegistration = registrationRepository.saveAndFlush(registration);
        }

        // Automatically issue a new ticket or renew the existing unused ticket (invalidating old QR code).
        ticketService.issueOrRenewTicket(savedRegistration, now.toInstant());

        long newConfirmedCount = registrationRepository.countByEventIdAndStatus(eventId, RegistrationStatus.CONFIRMED);
        long updatedActiveOffers = waitingListAllocator.countActiveOffers(eventId, now.toInstant());
        if (newConfirmedCount + updatedActiveOffers >= event.getCapacity() && event.getStatus() != EventStatus.FULL) {
            event.setStatus(EventStatus.FULL);
            eventRepository.saveAndFlush(event);
        }

        EventResponse response = eventMapper.toResponse(event, newConfirmedCount, List.of(normalizedUserId));
        response.setStatus(resolveEffectiveStatus(event, newConfirmedCount, updatedActiveOffers, now));

        eventPublisher.publishEvent(new NotificationCommand(
                normalizedUserId,
                eventId,
                NotificationType.REGISTRATION_CONFIRMED,
                "Registration confirmed: " + event.getTitle(),
                "Your registration for " + event.getTitle() + " on " + event.getDate() + " is confirmed.",
                "/events/" + eventId,
                "REG_CONFIRMED:" + eventId + ":" + normalizedUserId + ":" + now.toInstant().toEpochMilli()
        ));
        eventPublisher.publishEvent(new NotificationCommand(
                normalizedUserId,
                eventId,
                NotificationType.TICKET_AVAILABLE,
                "Ticket available: " + event.getTitle(),
                "Your electronic ticket and QR code for " + event.getTitle() + " are ready.",
                "/events/" + eventId + "/ticket",
                "TICKET_AVAIL:" + eventId + ":" + normalizedUserId + ":" + now.toInstant().toEpochMilli()
        ));

        return response;
    }

    @Override
    @Transactional
    public EventResponse unregister(UUID eventId, String userId) {
        String normalizedUserId = normalizeUserId(userId);
        Event event = eventRepository.findByIdForUpdate(eventId)
                .orElseThrow(() -> eventNotFound(eventId));

        Registration registration = registrationRepository.findByEventIdAndUserId(eventId, normalizedUserId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "REGISTRATION_NOT_FOUND",
                        "No registration found for this user and event."
                ));

        if (!Objects.equals(registration.getUserId(), normalizedUserId)) {
            throw new ConflictException(
                    "REGISTRATION_OWNERSHIP_MISMATCH",
                    "Registration does not belong to the specified user."
            );
        }
        if (registration.getStatus() == RegistrationStatus.CANCELLED) {
            throw new ConflictException(
                    "REGISTRATION_ALREADY_CANCELLED",
                    "This registration has already been cancelled."
            );
        }

        ZonedDateTime now = currentDateTime();
        if (event.getStatus() == EventStatus.CANCELLED) {
            throw new ConflictException("EVENT_CANCELLED", "Cannot modify registrations for a cancelled event.");
        }
        if (event.getStatus() == EventStatus.COMPLETED || hasEventStarted(event, now)) {
            throw new ConflictException(
                    "CANCELLATION_NOT_ALLOWED",
                    "Cannot cancel a registration after the event has started."
            );
        }

        boolean ticketUsed = ticketRepository.findByRegistrationId(registration.getId())
                .map(ticket -> Boolean.TRUE.equals(ticket.getUsed()))
                .orElse(false);
        if (ticketUsed) {
            throw new ConflictException(
                    "TICKET_ALREADY_USED",
                    "Cannot cancel a registration whose ticket has already been used."
            );
        }

        registration.setStatus(RegistrationStatus.CANCELLED);
        registrationRepository.saveAndFlush(registration);

        // Cancel all active session bookings linked to this registration in the same transaction.
        List<SessionBooking> activeSessionBookings = sessionBookingRepository
                .findByRegistrationIdAndStatus(registration.getId(), SessionBookingStatus.CONFIRMED);
        for (SessionBooking booking : activeSessionBookings) {
            booking.setStatus(SessionBookingStatus.CANCELLED);
            sessionBookingRepository.saveAndFlush(booking);
        }

        long newConfirmedCount = registrationRepository.countByEventIdAndStatus(eventId, RegistrationStatus.CONFIRMED);
        long remainingOffers = 0L;
        if (event.getStatus() != EventStatus.POSTPONED && event.getStatus() != EventStatus.CANCELLED) {
            WaitingListAllocator.AllocationResult allocation = waitingListAllocator.expireAndAllocate(event, now);
            remainingOffers = allocation != null
                    ? allocation.activeOffers()
                    : waitingListAllocator.countActiveOffers(eventId, now.toInstant());

            if (newConfirmedCount + remainingOffers < event.getCapacity() && event.getStatus() == EventStatus.FULL) {
                event.setStatus(EventStatus.REGISTRATION_OPEN);
                eventRepository.saveAndFlush(event);
            }
        }

        EventResponse response = eventMapper.toResponse(event, newConfirmedCount, List.of());
        response.setStatus(resolveEffectiveStatus(event, newConfirmedCount, remainingOffers, now));

        eventPublisher.publishEvent(new NotificationCommand(
                normalizedUserId,
                eventId,
                NotificationType.REGISTRATION_CANCELLED,
                "Registration cancelled: " + event.getTitle(),
                "Your registration for " + event.getTitle() + " has been cancelled.",
                "/events/" + eventId,
                "REG_CANCELLED:" + eventId + ":" + normalizedUserId + ":" + now.toInstant().toEpochMilli()
        ));

        return response;
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<RegistrationResponse> getEventRegistrations(
            UUID eventId,
            RegistrationStatus status,
            int page,
            int pageSize
    ) {
        if (!eventRepository.existsById(eventId)) {
            throw eventNotFound(eventId);
        }
        if (page < 1) {
            throw new BusinessException("INVALID_PAGINATION", "Page number must be greater than or equal to 1.");
        }
        if (pageSize < 1 || pageSize > MAX_PAGE_SIZE) {
            throw new BusinessException(
                    "INVALID_PAGINATION",
                    "Page size must be between 1 and " + MAX_PAGE_SIZE + "."
            );
        }

        Pageable pageable = PageRequest.of(page - 1, pageSize, DEFAULT_REGISTRATION_SORT);
        Page<Registration> springPage = (status == null)
                ? registrationRepository.findByEventId(eventId, pageable)
                : registrationRepository.findByEventIdAndStatus(eventId, status, pageable);

        List<RegistrationResponse> items = springPage.getContent().stream()
                .map(registrationMapper::toResponse)
                .toList();
        return PageResponse.from(springPage, items);
    }

    @Override
    @Transactional(readOnly = true)
    public List<RegistrationResponse> getUserRegistrations(String userId) {
        String normalizedUserId = normalizeUserId(userId);
        return registrationRepository.findByUserId(normalizedUserId).stream()
                .sorted(Comparator.comparing(Registration::getRegisteredAt, Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(Registration::getId, Comparator.nullsLast(Comparator.naturalOrder())))
                .map(registrationMapper::toResponse)
                .toList();
    }

    private EventStatus resolveEffectiveStatus(Event event, long confirmedCount, long activeOffers, ZonedDateTime now) {
        if (event.getStatus() == EventStatus.CANCELLED) {
            return EventStatus.CANCELLED;
        }
        if (event.getStatus() == EventStatus.POSTPONED) {
            return EventStatus.POSTPONED;
        }
        if (event.getStatus() == EventStatus.COMPLETED || hasEventEnded(event, now)) {
            return EventStatus.COMPLETED;
        }
        if (confirmedCount + activeOffers >= event.getCapacity()) {
            return EventStatus.FULL;
        }
        if (event.getStatus() == EventStatus.FULL) {
            return EventStatus.REGISTRATION_OPEN;
        }
        return event.getStatus();
    }

    private boolean hasEventStarted(Event event, ZonedDateTime now) {
        if (event.getDate() == null) {
            return false;
        }
        LocalDate today = now.toLocalDate();
        if (event.getDate().isBefore(today)) {
            return true;
        }
        if (event.getDate().isAfter(today)) {
            return false;
        }
        LocalTime startTime = extractTime(event.getTimeRange(), true);
        return startTime != null && !startTime.isAfter(now.toLocalTime());
    }

    private boolean hasEventEnded(Event event, ZonedDateTime now) {
        if (event.getDate() == null) {
            return false;
        }
        LocalDate today = now.toLocalDate();
        if (event.getDate().isBefore(today)) {
            return true;
        }
        if (event.getDate().isAfter(today)) {
            return false;
        }
        LocalTime endTime = extractTime(event.getTimeRange(), false);
        return endTime != null && !endTime.isAfter(now.toLocalTime());
    }

    private LocalTime extractTime(String timeRange, boolean start) {
        if (timeRange == null) {
            return null;
        }
        Matcher matcher = TIME_RANGE_PATTERN.matcher(timeRange.trim());
        if (!matcher.matches()) {
            return null;
        }
        int hour = Integer.parseInt(matcher.group(start ? 1 : 3));
        int minute = Integer.parseInt(matcher.group(start ? 2 : 4));
        return LocalTime.of(hour, minute);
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
