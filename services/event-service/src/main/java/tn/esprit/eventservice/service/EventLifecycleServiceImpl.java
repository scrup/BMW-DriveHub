package tn.esprit.eventservice.service;

import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.eventservice.dto.EventHistoryResponse;
import tn.esprit.eventservice.dto.EventImpactResponse;
import tn.esprit.eventservice.dto.EventLifecycleRequest;
import tn.esprit.eventservice.dto.EventResponse;
import tn.esprit.eventservice.dto.RescheduleEventRequest;
import tn.esprit.eventservice.dto.SessionRescheduleAdjustment;
import tn.esprit.eventservice.entity.Event;
import tn.esprit.eventservice.entity.EventHistory;
import tn.esprit.eventservice.entity.EventSession;
import tn.esprit.eventservice.entity.Registration;
import tn.esprit.eventservice.entity.SessionBooking;
import tn.esprit.eventservice.entity.WaitingListEntry;
import tn.esprit.eventservice.enums.EventAction;
import tn.esprit.eventservice.enums.EventStatus;
import tn.esprit.eventservice.enums.NotificationType;
import tn.esprit.eventservice.enums.RegistrationStatus;
import tn.esprit.eventservice.enums.SessionBookingStatus;
import tn.esprit.eventservice.enums.SessionStatus;
import tn.esprit.eventservice.enums.WaitingListStatus;
import tn.esprit.eventservice.exception.BusinessException;
import tn.esprit.eventservice.exception.ConflictException;
import tn.esprit.eventservice.exception.ResourceNotFoundException;
import tn.esprit.eventservice.mapper.EventHistoryMapper;
import tn.esprit.eventservice.mapper.EventMapper;
import tn.esprit.eventservice.repository.EventHistoryRepository;
import tn.esprit.eventservice.repository.EventRepository;
import tn.esprit.eventservice.repository.EventSessionRepository;
import tn.esprit.eventservice.repository.RegistrationRepository;
import tn.esprit.eventservice.repository.SessionBookingRepository;
import tn.esprit.eventservice.repository.TicketRepository;
import tn.esprit.eventservice.repository.WaitingListRepository;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class EventLifecycleServiceImpl implements IEventLifecycleService {

    private static final int MAX_REASON_LENGTH = 500;
    private static final int MAX_ACTOR_LENGTH = 64;
    private static final Pattern TIME_RANGE_PATTERN =
            Pattern.compile("^([01]\\d|2[0-3]):([0-5]\\d)\\s*[–-]\\s*([01]\\d|2[0-3]):([0-5]\\d)$");

    private final EventRepository eventRepository;
    private final RegistrationRepository registrationRepository;
    private final TicketRepository ticketRepository;
    private final WaitingListRepository waitingListRepository;
    private final EventHistoryRepository eventHistoryRepository;
    private final EventSessionRepository eventSessionRepository;
    private final SessionBookingRepository sessionBookingRepository;
    private final WaitingListAllocator waitingListAllocator;
    private final EventMapper eventMapper;
    private final EventHistoryMapper eventHistoryMapper;
    private final ApplicationEventPublisher eventPublisher;

    @Override
    @Transactional
    public EventResponse cancelEvent(UUID eventId, EventLifecycleRequest request) {
        String reason = normalizeReason(request != null ? request.getReason() : null);
        String performedBy = normalizeActor(request != null ? request.getPerformedBy() : null);

        Event event = eventRepository.findByIdForUpdate(eventId)
                .orElseThrow(() -> eventNotFound(eventId));

        ZonedDateTime now = waitingListAllocator.currentDateTime();
        Instant nowInstant = now.toInstant();

        if (event.getStatus() == EventStatus.CANCELLED) {
            throw new ConflictException("EVENT_ALREADY_CANCELLED", "This event has already been cancelled.");
        }
        if (event.getStatus() == EventStatus.COMPLETED || waitingListAllocator.hasEventStarted(event, now)) {
            throw new ConflictException(
                    "EVENT_ALREADY_STARTED",
                    "Cannot cancel an event that has already started or completed."
            );
        }

        EventStatus previousStatus = event.getStatus();
        event.setStatus(EventStatus.CANCELLED);
        event.setCancellationReason(reason);
        event.setCancelledAt(nowInstant);
        event.setCancelledBy(performedBy);
        Event saved = eventRepository.saveAndFlush(event);

        // Cancel all CONFIRMED registrations without deleting history (invalidates tickets automatically).
        List<Registration> confirmedRegs = registrationRepository
                .findByEventIdAndStatus(eventId, RegistrationStatus.CONFIRMED);
        for (Registration reg : confirmedRegs) {
            reg.setStatus(RegistrationStatus.CANCELLED);
            registrationRepository.saveAndFlush(reg);
            eventPublisher.publishEvent(new NotificationCommand(
                    reg.getUserId(),
                    eventId,
                    NotificationType.EVENT_CANCELLED,
                    "Event cancelled: " + saved.getTitle(),
                    saved.getTitle() + " has been cancelled. Reason: " + reason,
                    "/events/" + eventId,
                    "EVENT_CANCELLED:" + eventId + ":" + reg.getUserId()
            ));
        }

        // Cancel all active WAITING and OFFERED waiting list entries.
        List<WaitingListEntry> waitingEntries = waitingListRepository
                .findByEventIdAndStatusOrderByJoinedAtAscIdAsc(eventId, WaitingListStatus.WAITING);
        for (WaitingListEntry entry : waitingEntries) {
            entry.setStatus(WaitingListStatus.CANCELLED);
            entry.setOfferedAt(null);
            entry.setExpiresAt(null);
            waitingListRepository.saveAndFlush(entry);
        }

        List<WaitingListEntry> offeredEntries = waitingListRepository
                .findByEventIdAndStatusOrderByJoinedAtAscIdAsc(eventId, WaitingListStatus.OFFERED);
        for (WaitingListEntry entry : offeredEntries) {
            entry.setStatus(WaitingListStatus.CANCELLED);
            entry.setOfferedAt(null);
            entry.setExpiresAt(null);
            waitingListRepository.saveAndFlush(entry);
        }

        // Cancel all active sessions and their confirmed bookings without deleting history.
        List<EventSession> sessions = eventSessionRepository.findByEventIdForUpdate(eventId);
        for (EventSession session : sessions) {
            if (session.getStatus() != SessionStatus.CANCELLED) {
                session.setStatus(SessionStatus.CANCELLED);
                eventSessionRepository.saveAndFlush(session);
            }
            List<SessionBooking> confirmedBookings = sessionBookingRepository
                    .findBySessionIdAndStatus(session.getId(), SessionBookingStatus.CONFIRMED);
            for (SessionBooking booking : confirmedBookings) {
                booking.setStatus(SessionBookingStatus.CANCELLED);
                sessionBookingRepository.saveAndFlush(booking);
            }
        }

        recordHistory(
                saved,
                EventAction.CANCELLED,
                previousStatus,
                EventStatus.CANCELLED,
                saved.getDate(),
                saved.getDate(),
                saved.getTimeRange(),
                saved.getTimeRange(),
                reason,
                performedBy,
                nowInstant
        );

        return eventMapper.toResponse(saved, 0L, List.of());
    }

    @Override
    @Transactional
    public EventResponse postponeEvent(UUID eventId, EventLifecycleRequest request) {
        String reason = normalizeReason(request != null ? request.getReason() : null);
        String performedBy = normalizeActor(request != null ? request.getPerformedBy() : null);

        Event event = eventRepository.findByIdForUpdate(eventId)
                .orElseThrow(() -> eventNotFound(eventId));

        ZonedDateTime now = waitingListAllocator.currentDateTime();
        Instant nowInstant = now.toInstant();

        if (event.getStatus() == EventStatus.CANCELLED) {
            throw new ConflictException("EVENT_CANCELLED", "Cannot postpone a cancelled event.");
        }
        if (event.getStatus() == EventStatus.POSTPONED) {
            throw new ConflictException("EVENT_ALREADY_POSTPONED", "This event is already postponed.");
        }
        if (event.getStatus() == EventStatus.COMPLETED || waitingListAllocator.hasEventStarted(event, now)) {
            throw new ConflictException(
                    "EVENT_ALREADY_STARTED",
                    "Cannot postpone an event that has already started or completed."
            );
        }

        EventStatus previousStatus = event.getStatus();
        event.setStatus(EventStatus.POSTPONED);
        event.setPostponementReason(reason);
        event.setPostponedAt(nowInstant);
        event.setPostponedBy(performedBy);
        Event saved = eventRepository.saveAndFlush(event);

        // Return active OFFERED entries back to WAITING while preserving their original joinedAt FIFO priority.
        List<WaitingListEntry> offeredEntries = waitingListRepository
                .findByEventIdAndStatusOrderByJoinedAtAscIdAsc(eventId, WaitingListStatus.OFFERED);
        for (WaitingListEntry entry : offeredEntries) {
            entry.setStatus(WaitingListStatus.WAITING);
            entry.setOfferedAt(null);
            entry.setExpiresAt(null);
            waitingListRepository.saveAndFlush(entry);
        }

        recordHistory(
                saved,
                EventAction.POSTPONED,
                previousStatus,
                EventStatus.POSTPONED,
                saved.getDate(),
                saved.getDate(),
                saved.getTimeRange(),
                saved.getTimeRange(),
                reason,
                performedBy,
                nowInstant
        );

        long confirmedCount = registrationRepository.countByEventIdAndStatus(eventId, RegistrationStatus.CONFIRMED);
        for (String userId : registrationRepository.findConfirmedUserIdsByEventId(eventId)) {
            eventPublisher.publishEvent(new NotificationCommand(
                    userId,
                    eventId,
                    NotificationType.EVENT_POSTPONED,
                    "Event postponed: " + saved.getTitle(),
                    saved.getTitle() + " has been postponed. Reason: " + reason,
                    "/events/" + eventId,
                    "EVENT_POSTPONED:" + eventId + ":" + userId + ":" + nowInstant.toEpochMilli()
            ));
        }
        return eventMapper.toResponse(saved, confirmedCount, List.of());
    }

    @Override
    @Transactional
    public EventResponse rescheduleEvent(UUID eventId, RescheduleEventRequest request) {
        if (request == null) {
            throw new BusinessException("INVALID_REQUEST", "Reschedule request body is required.");
        }
        String reason = normalizeReason(request.getReason());
        String performedBy = normalizeActor(request.getPerformedBy());
        LocalDate newDate = request.getNewDate();
        if (newDate == null) {
            throw new BusinessException("INVALID_REQUEST", "New event date is required.");
        }
        ParsedTimeRange parsedTime = parseAndValidateTimeRange(request.getNewTimeRange());

        Event event = eventRepository.findByIdForUpdate(eventId)
                .orElseThrow(() -> eventNotFound(eventId));

        if (event.getStatus() == EventStatus.CANCELLED) {
            throw new ConflictException("EVENT_CANCELLED", "Cannot reschedule a cancelled event.");
        }
        if (event.getStatus() != EventStatus.POSTPONED) {
            throw new ConflictException(
                    "EVENT_NOT_POSTPONED",
                    "Only a POSTPONED event can be rescheduled."
            );
        }

        ZonedDateTime now = waitingListAllocator.currentDateTime();
        Instant nowInstant = now.toInstant();
        ensureNotInPast(newDate, parsedTime.startTime(), now);

        EventStatus targetStatus = request.getTargetStatus() != null
                ? request.getTargetStatus()
                : EventStatus.REGISTRATION_OPEN;
        if (targetStatus != EventStatus.REGISTRATION_OPEN && targetStatus != EventStatus.UPCOMING) {
            throw new BusinessException(
                    "INVALID_STATUS_TRANSITION",
                    "Target status when rescheduling must be REGISTRATION_OPEN or UPCOMING."
            );
        }

        EventStatus previousStatus = event.getStatus();
        LocalDate previousDate = event.getDate();
        String previousTimeRange = event.getTimeRange();

        // Validate and apply any session schedule adjustments before committing the reschedule.
        List<EventSession> sessions = eventSessionRepository.findByEventIdForUpdate(eventId);
        applyAndValidateSessionAdjustments(
                sessions,
                request.getSessionAdjustments(),
                parsedTime.startTime(),
                parsedTime.endTime()
        );

        event.setDate(newDate);
        event.setTimeRange(parsedTime.normalized());

        long confirmedCount = registrationRepository.countByEventIdAndStatus(eventId, RegistrationStatus.CONFIRMED);
        EventStatus newStatus = confirmedCount >= event.getCapacity() ? EventStatus.FULL : targetStatus;
        event.setStatus(newStatus);
        Event saved = eventRepository.saveAndFlush(event);

        // Relaunch FIFO allocation only when reopening registrations.
        if (saved.getStatus() == EventStatus.REGISTRATION_OPEN) {
            waitingListAllocator.expireAndAllocate(saved, now);
        }

        recordHistory(
                saved,
                EventAction.RESCHEDULED,
                previousStatus,
                saved.getStatus(),
                previousDate,
                saved.getDate(),
                previousTimeRange,
                saved.getTimeRange(),
                reason,
                performedBy,
                nowInstant
        );

        long activeOffers = waitingListAllocator.countActiveOffers(eventId, nowInstant);
        for (String userId : registrationRepository.findConfirmedUserIdsByEventId(eventId)) {
            eventPublisher.publishEvent(new NotificationCommand(
                    userId,
                    eventId,
                    NotificationType.EVENT_RESCHEDULED,
                    "Event rescheduled: " + saved.getTitle(),
                    saved.getTitle() + " has been rescheduled to " + saved.getDate() + " (" + saved.getTimeRange() + ").",
                    "/events/" + eventId,
                    "EVENT_RESCHEDULED:" + eventId + ":" + userId + ":" + nowInstant.toEpochMilli()
            ));
        }
        EventResponse response = eventMapper.toResponse(saved, confirmedCount, List.of());
        if (saved.getStatus() != EventStatus.UPCOMING && confirmedCount + activeOffers >= saved.getCapacity()) {
            response.setStatus(EventStatus.FULL);
        }
        return response;
    }

    @Override
    @Transactional(readOnly = true)
    public List<EventHistoryResponse> getEventHistory(UUID eventId) {
        if (!eventRepository.existsById(eventId)) {
            throw eventNotFound(eventId);
        }
        return eventHistoryRepository.findByEventIdOrderByPerformedAtDescIdAsc(eventId).stream()
                .map(eventHistoryMapper::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public EventImpactResponse getEventImpact(UUID eventId) {
        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> eventNotFound(eventId));

        long confirmedRegistrations = registrationRepository
                .countByEventIdAndStatus(eventId, RegistrationStatus.CONFIRMED);
        long activeTickets = ticketRepository
                .countByRegistrationEventIdAndRegistrationStatusAndUsedFalse(eventId, RegistrationStatus.CONFIRMED);
        long usedTickets = ticketRepository
                .countByRegistrationEventIdAndUsedTrue(eventId);
        long waitingEntries = waitingListRepository
                .countByEventIdAndStatus(eventId, WaitingListStatus.WAITING);
        long offeredEntries = waitingListRepository
                .countByEventIdAndStatus(eventId, WaitingListStatus.OFFERED);

        return EventImpactResponse.builder()
                .eventId(eventId)
                .currentStatus(event.getStatus())
                .confirmedRegistrations(confirmedRegistrations)
                .activeTickets(activeTickets)
                .usedTickets(usedTickets)
                .waitingEntries(waitingEntries)
                .offeredEntries(offeredEntries)
                .build();
    }

    private void recordHistory(
            Event event,
            EventAction action,
            EventStatus previousStatus,
            EventStatus newStatus,
            LocalDate previousDate,
            LocalDate newDate,
            String previousTimeRange,
            String newTimeRange,
            String reason,
            String performedBy,
            Instant performedAt
    ) {
        eventHistoryRepository.saveAndFlush(EventHistory.builder()
                .event(event)
                .action(action)
                .previousStatus(previousStatus)
                .newStatus(newStatus)
                .previousDate(previousDate)
                .newDate(newDate)
                .previousTimeRange(previousTimeRange)
                .newTimeRange(newTimeRange)
                .reason(reason)
                .performedBy(performedBy)
                .performedAt(performedAt)
                .build());
    }

    private ParsedTimeRange parseAndValidateTimeRange(String rawTimeRange) {
        if (rawTimeRange == null || rawTimeRange.trim().isEmpty()) {
            throw new BusinessException("INVALID_TIME_RANGE", "New event hours are required.");
        }
        Matcher matcher = TIME_RANGE_PATTERN.matcher(rawTimeRange.trim());
        if (!matcher.matches()) {
            throw new BusinessException(
                    "INVALID_TIME_RANGE",
                    "Event hours must follow the format HH:mm – HH:mm (or HH:mm - HH:mm)."
            );
        }
        LocalTime startTime = LocalTime.of(Integer.parseInt(matcher.group(1)), Integer.parseInt(matcher.group(2)));
        LocalTime endTime = LocalTime.of(Integer.parseInt(matcher.group(3)), Integer.parseInt(matcher.group(4)));
        if (!endTime.isAfter(startTime)) {
            throw new BusinessException(
                    "INVALID_TIME_RANGE",
                    "Event end time must be after start time (single-day events only)."
            );
        }
        return new ParsedTimeRange(startTime, endTime, String.format("%s – %s", startTime, endTime));
    }

    private void ensureNotInPast(LocalDate date, LocalTime startTime, ZonedDateTime now) {
        LocalDate today = now.toLocalDate();
        if (date.isBefore(today)) {
            throw new BusinessException("EVENT_IN_PAST", "Event date cannot be in the past.");
        }
        if (date.isEqual(today) && !startTime.isAfter(now.toLocalTime())) {
            throw new BusinessException("EVENT_IN_PAST", "Event start time cannot be in the past.");
        }
    }

    private String normalizeReason(String reason) {
        if (reason == null || reason.trim().isEmpty()) {
            throw new BusinessException("INVALID_REASON", "A reason is required.");
        }
        String trimmed = reason.trim();
        if (trimmed.length() < 5 || trimmed.length() > MAX_REASON_LENGTH) {
            throw new BusinessException(
                    "INVALID_REASON",
                    "Reason must be between 5 and " + MAX_REASON_LENGTH + " characters."
            );
        }
        return trimmed;
    }

    private String normalizeActor(String actor) {
        if (actor == null || actor.trim().isEmpty()) {
            throw new BusinessException("INVALID_ACTOR", "Actor identifier (performedBy) is required.");
        }
        String trimmed = actor.trim();
        if (trimmed.length() > MAX_ACTOR_LENGTH) {
            throw new BusinessException(
                    "INVALID_ACTOR",
                    "Actor identifier must not exceed " + MAX_ACTOR_LENGTH + " characters."
            );
        }
        return trimmed;
    }

    private void applyAndValidateSessionAdjustments(
            List<EventSession> sessions,
            List<SessionRescheduleAdjustment> adjustments,
            LocalTime eventStart,
            LocalTime eventEnd
    ) {
        if (sessions.isEmpty()) {
            if (adjustments != null && !adjustments.isEmpty()) {
                throw new ResourceNotFoundException("SESSION_NOT_FOUND", "No sessions exist for this event.");
            }
            return;
        }

        Map<UUID, EventSession> sessionById = sessions.stream()
                .collect(Collectors.toMap(EventSession::getId, Function.identity()));

        if (adjustments != null) {
            for (SessionRescheduleAdjustment adjustment : adjustments) {
                EventSession session = sessionById.get(adjustment.getSessionId());
                if (session == null) {
                    throw new ResourceNotFoundException(
                            "SESSION_NOT_FOUND",
                            "Session not found in this event: " + adjustment.getSessionId()
                    );
                }
                if (session.getStatus() == SessionStatus.CANCELLED) {
                    throw new ConflictException(
                            "SESSION_CANCELLED",
                            "Cannot adjust schedule of cancelled session: " + session.getTitle()
                    );
                }
                if (adjustment.getNewStartTime() == null || adjustment.getNewEndTime() == null
                        || !adjustment.getNewEndTime().isAfter(adjustment.getNewStartTime())) {
                    throw new BusinessException(
                            "INVALID_TIME_RANGE",
                            "Adjusted end time must be strictly after start time for session: " + session.getTitle()
                    );
                }
                session.setStartTime(adjustment.getNewStartTime());
                session.setEndTime(adjustment.getNewEndTime());
                eventSessionRepository.saveAndFlush(session);
            }
        }

        List<EventSession> activeSessions = sessions.stream()
                .filter(s -> s.getStatus() != SessionStatus.CANCELLED)
                .toList();

        List<String> incompatible = activeSessions.stream()
                .filter(s -> s.getStartTime().isBefore(eventStart) || s.getEndTime().isAfter(eventEnd))
                .map(s -> s.getTitle() + " (" + s.getId() + ": " + s.getStartTime() + "-" + s.getEndTime() + ")")
                .toList();

        if (!incompatible.isEmpty()) {
            throw new BusinessException(
                    "SESSION_SCHEDULE_INCOMPATIBLE",
                    "The following sessions do not fit within the new event hours ("
                            + eventStart + "-" + eventEnd + "): " + String.join(", ", incompatible)
            );
        }

        for (int i = 0; i < activeSessions.size(); i++) {
            EventSession a = activeSessions.get(i);
            String venueA = a.getLocation().trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
            for (int j = i + 1; j < activeSessions.size(); j++) {
                EventSession b = activeSessions.get(j);
                String venueB = b.getLocation().trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
                if (venueA.equals(venueB)
                        && a.getStartTime().isBefore(b.getEndTime())
                        && a.getEndTime().isAfter(b.getStartTime())) {
                    throw new ConflictException(
                            "SESSION_LOCATION_CONFLICT",
                            "Sessions '" + a.getTitle() + "' and '" + b.getTitle()
                                    + "' overlap at location '" + a.getLocation() + "'."
                    );
                }
            }
        }
    }

    private ResourceNotFoundException eventNotFound(UUID eventId) {
        return new ResourceNotFoundException("EVENT_NOT_FOUND", "Event not found: " + eventId);
    }

    private record ParsedTimeRange(LocalTime startTime, LocalTime endTime, String normalized) {
    }
}
