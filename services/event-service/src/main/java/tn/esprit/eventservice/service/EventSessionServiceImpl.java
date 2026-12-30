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
import org.springframework.transaction.support.TransactionTemplate;
import tn.esprit.eventservice.dto.EventSessionRequest;
import tn.esprit.eventservice.dto.EventSessionResponse;
import tn.esprit.eventservice.dto.PageResponse;
import tn.esprit.eventservice.dto.SessionBookingResponse;
import tn.esprit.eventservice.entity.Event;
import tn.esprit.eventservice.entity.EventSession;
import tn.esprit.eventservice.entity.Registration;
import tn.esprit.eventservice.entity.SessionBooking;
import tn.esprit.eventservice.enums.EventStatus;
import tn.esprit.eventservice.enums.NotificationType;
import tn.esprit.eventservice.enums.RegistrationStatus;
import tn.esprit.eventservice.enums.SessionBookingStatus;
import tn.esprit.eventservice.enums.SessionStatus;
import tn.esprit.eventservice.exception.BusinessException;
import tn.esprit.eventservice.exception.ConflictException;
import tn.esprit.eventservice.exception.ResourceNotFoundException;
import tn.esprit.eventservice.mapper.EventSessionMapper;
import tn.esprit.eventservice.mapper.SessionBookingMapper;
import tn.esprit.eventservice.repository.EventRepository;
import tn.esprit.eventservice.repository.EventSessionRepository;
import tn.esprit.eventservice.repository.RegistrationRepository;
import tn.esprit.eventservice.repository.SessionBookingRepository;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class EventSessionServiceImpl implements IEventSessionService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_USER_ID_LENGTH = 64;
    private static final Pattern TIME_RANGE_PATTERN =
            Pattern.compile("^([01]\\d|2[0-3]):([0-5]\\d)\\s*[–-]\\s*([01]\\d|2[0-3]):([0-5]\\d)$");
    private static final Sort DEFAULT_BOOKING_SORT =
            Sort.by(Sort.Direction.ASC, "bookedAt").and(Sort.by(Sort.Direction.ASC, "id"));

    private final EventRepository eventRepository;
    private final EventSessionRepository eventSessionRepository;
    private final RegistrationRepository registrationRepository;
    private final SessionBookingRepository sessionBookingRepository;
    private final EventSessionMapper eventSessionMapper;
    private final SessionBookingMapper sessionBookingMapper;
    private final TransactionTemplate transactionTemplate;
    private final ApplicationEventPublisher eventPublisher;

    @Value("${event.timezone:Africa/Tunis}")
    private String timezone = "Africa/Tunis";

    // Overridable in unit tests for deterministic date/time assertions.
    private Clock clock;

    @Override
    @Transactional
    public EventSessionResponse createSession(UUID eventId, EventSessionRequest request) {
        Event event = eventRepository.findByIdForUpdate(eventId)
                .orElseThrow(() -> eventNotFound(eventId));

        ZonedDateTime now = currentDateTime();
        ensureEventMutableForSessions(event, now);

        EventSessionRequest normalized = normalizeAndValidateRequest(request, event);
        List<EventSession> existingSessions = eventSessionRepository.findByEventIdForUpdate(eventId);
        ensureNoLocationTimeConflict(null, normalized.getLocation(), normalized.getStartTime(), normalized.getEndTime(), existingSessions);

        EventSession session = eventSessionMapper.toEntity(normalized, event);
        EventSession saved = eventSessionRepository.saveAndFlush(session);
        return eventSessionMapper.toResponse(saved, resolveEffectiveStatus(saved, event, now), 0L, false);
    }

    @Override
    public EventSessionResponse updateSession(UUID sessionId, EventSessionRequest request) {
        UUID eventId = eventSessionRepository.findEventIdById(sessionId)
                .orElseThrow(() -> sessionNotFound(sessionId));

        return transactionTemplate.execute(status -> {
            // Enforce consistent locking order: Event -> EventSession as the first statements in the tx.
            Event event = eventRepository.findByIdForUpdate(eventId)
                    .orElseThrow(() -> eventNotFound(eventId));
            List<EventSession> eventSessions = eventSessionRepository.findByEventIdForUpdate(eventId);
            EventSession session = eventSessions.stream()
                    .filter(s -> s.getId().equals(sessionId))
                    .findFirst()
                    .orElseThrow(() -> sessionNotFound(sessionId));

            ZonedDateTime now = currentDateTime();
            ensureEventMutableForSessions(event, now);

            if (session.getStatus() == SessionStatus.CANCELLED) {
                throw new ConflictException("SESSION_CANCELLED", "A cancelled session cannot be modified.");
            }
            if (resolveEffectiveStatus(session, event, now) == SessionStatus.COMPLETED) {
                throw new ConflictException("SESSION_COMPLETED", "A completed session cannot be modified.");
            }

            EventSessionRequest normalized = normalizeAndValidateRequest(request, event);

            long confirmedBookings = sessionBookingRepository.countBySessionIdAndStatus(
                    sessionId, SessionBookingStatus.CONFIRMED);
            if (normalized.getCapacity() < confirmedBookings) {
                throw new ConflictException(
                        "CAPACITY_BELOW_BOOKINGS",
                        "Session capacity cannot be less than confirmed bookings (" + confirmedBookings + ")."
                );
            }

            ensureNoLocationTimeConflict(
                    sessionId,
                    normalized.getLocation(),
                    normalized.getStartTime(),
                    normalized.getEndTime(),
                    eventSessions
            );

            eventSessionMapper.updateEntity(session, normalized);
            EventSession saved = eventSessionRepository.saveAndFlush(session);
            return eventSessionMapper.toResponse(
                    saved,
                    resolveEffectiveStatus(saved, event, now),
                    confirmedBookings,
                    false
            );
        });
    }

    @Override
    public void deleteSession(UUID sessionId) {
        UUID eventId = eventSessionRepository.findEventIdById(sessionId)
                .orElseThrow(() -> sessionNotFound(sessionId));

        transactionTemplate.executeWithoutResult(status -> {
            eventRepository.findByIdForUpdate(eventId)
                    .orElseThrow(() -> eventNotFound(eventId));
            EventSession session = eventSessionRepository.findByIdForUpdate(sessionId)
                    .orElseThrow(() -> sessionNotFound(sessionId));

            if (sessionBookingRepository.existsBySessionId(sessionId)) {
                throw new ConflictException(
                        "SESSION_HAS_BOOKINGS",
                        "Cannot delete a session that has existing booking history."
                );
            }

            eventSessionRepository.delete(session);
        });
    }

    @Override
    public EventSessionResponse cancelSession(UUID sessionId) {
        UUID eventId = eventSessionRepository.findEventIdById(sessionId)
                .orElseThrow(() -> sessionNotFound(sessionId));

        return transactionTemplate.execute(status -> {
            Event event = eventRepository.findByIdForUpdate(eventId)
                    .orElseThrow(() -> eventNotFound(eventId));
            EventSession session = eventSessionRepository.findByIdForUpdate(sessionId)
                    .orElseThrow(() -> sessionNotFound(sessionId));

            ZonedDateTime now = currentDateTime();
            if (session.getStatus() == SessionStatus.CANCELLED) {
                throw new ConflictException("SESSION_ALREADY_CANCELLED", "This session has already been cancelled.");
            }
            if (resolveEffectiveStatus(session, event, now) == SessionStatus.COMPLETED
                    || hasSessionStarted(event, session, now)) {
                throw new ConflictException(
                        "SESSION_ALREADY_STARTED",
                        "Cannot cancel a session that has already started or completed."
                );
            }

            session.setStatus(SessionStatus.CANCELLED);
            EventSession saved = eventSessionRepository.saveAndFlush(session);

            List<SessionBooking> confirmedBookings = sessionBookingRepository
                    .findBySessionIdAndStatus(sessionId, SessionBookingStatus.CONFIRMED);
            for (SessionBooking booking : confirmedBookings) {
                booking.setStatus(SessionBookingStatus.CANCELLED);
                sessionBookingRepository.saveAndFlush(booking);
                eventPublisher.publishEvent(new NotificationCommand(
                        booking.getRegistration().getUserId(),
                        eventId,
                        NotificationType.SESSION_CANCELLED,
                        "Session cancelled: " + saved.getTitle(),
                        "The session " + saved.getTitle() + " for " + event.getTitle() + " has been cancelled.",
                        "/events/" + eventId + "/sessions",
                        "SESSION_CANCELLED:" + sessionId + ":" + booking.getRegistration().getUserId()
                ));
            }

            return eventSessionMapper.toResponse(saved, SessionStatus.CANCELLED, 0L, false);
        });
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<SessionBookingResponse> getSessionBookings(
            UUID sessionId,
            SessionBookingStatus status,
            int page,
            int pageSize
    ) {
        if (!eventSessionRepository.existsById(sessionId)) {
            throw sessionNotFound(sessionId);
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

        Pageable pageable = PageRequest.of(page - 1, pageSize, DEFAULT_BOOKING_SORT);
        Page<SessionBooking> springPage = (status == null)
                ? sessionBookingRepository.findBySessionId(sessionId, pageable)
                : sessionBookingRepository.findBySessionIdAndStatus(sessionId, status, pageable);

        List<SessionBookingResponse> items = springPage.getContent().stream()
                .map(sessionBookingMapper::toResponse)
                .toList();
        return PageResponse.from(springPage, items);
    }

    @Override
    @Transactional(readOnly = true)
    public List<EventSessionResponse> getEventSessions(UUID eventId, String userId) {
        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> eventNotFound(eventId));

        List<EventSession> sessions = eventSessionRepository.findByEventIdOrderByStartTimeAscIdAsc(eventId);
        if (sessions.isEmpty()) {
            return List.of();
        }

        List<UUID> sessionIds = sessions.stream().map(EventSession::getId).toList();
        Map<UUID, Long> bookedCounts = new HashMap<>();
        for (Object[] row : sessionBookingRepository.countBySessionIdsAndStatus(
                sessionIds, SessionBookingStatus.CONFIRMED)) {
            bookedCounts.put((UUID) row[0], ((Number) row[1]).longValue());
        }

        Set<UUID> userBookedSessionIds = Set.of();
        if (userId != null && !userId.isBlank()) {
            String normalizedUserId = normalizeUserId(userId);
            userBookedSessionIds = sessionBookingRepository
                    .findByEventIdAndUserIdAndStatus(eventId, normalizedUserId, SessionBookingStatus.CONFIRMED)
                    .stream()
                    .map(sb -> sb.getSession().getId())
                    .collect(Collectors.toSet());
        }

        ZonedDateTime now = currentDateTime();
        Set<UUID> finalBookedIds = userBookedSessionIds;
        return sessions.stream()
                .map(session -> eventSessionMapper.toResponse(
                        session,
                        resolveEffectiveStatus(session, event, now),
                        bookedCounts.getOrDefault(session.getId(), 0L),
                        finalBookedIds.contains(session.getId())
                ))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public EventSessionResponse getSessionById(UUID sessionId, String userId) {
        EventSession session = eventSessionRepository.findById(sessionId)
                .orElseThrow(() -> sessionNotFound(sessionId));
        Event event = session.getEvent();
        ZonedDateTime now = currentDateTime();
        long bookedCount = sessionBookingRepository.countBySessionIdAndStatus(
                sessionId, SessionBookingStatus.CONFIRMED);

        boolean bookedByUser = false;
        if (userId != null && !userId.isBlank()) {
            String normalizedUserId = normalizeUserId(userId);
            Optional<Registration> regOpt = registrationRepository.findByEventIdAndUserId(
                    event.getId(), normalizedUserId);
            if (regOpt.isPresent()) {
                bookedByUser = sessionBookingRepository
                        .findBySessionIdAndRegistrationId(sessionId, regOpt.get().getId())
                        .map(sb -> sb.getStatus() == SessionBookingStatus.CONFIRMED)
                        .orElse(false);
            }
        }

        return eventSessionMapper.toResponse(
                session,
                resolveEffectiveStatus(session, event, now),
                bookedCount,
                bookedByUser
        );
    }

    @Override
    public EventSessionResponse bookSession(UUID sessionId, String userId) {
        String normalizedUserId = normalizeUserId(userId);
        UUID eventId = eventSessionRepository.findEventIdById(sessionId)
                .orElseThrow(() -> sessionNotFound(sessionId));

        return transactionTemplate.execute(status -> {
            // Consistent locking order as the first statements in the tx: Event -> EventSession.
            Event event = eventRepository.findByIdForUpdate(eventId)
                    .orElseThrow(() -> eventNotFound(eventId));
            EventSession session = eventSessionRepository.findByIdForUpdate(sessionId)
                    .orElseThrow(() -> sessionNotFound(sessionId));

            ZonedDateTime now = currentDateTime();
            ensureBookableState(event, session, now);

            if (Boolean.FALSE.equals(session.getBookingRequired())) {
                throw new BusinessException(
                        "BOOKING_NOT_REQUIRED",
                        "This session is open to all registered participants and does not require a booking."
                );
            }

            Registration registration = registrationRepository.findByEventIdAndUserId(eventId, normalizedUserId)
                    .filter(reg -> reg.getStatus() == RegistrationStatus.CONFIRMED)
                    .orElseThrow(() -> new ConflictException(
                            "EVENT_REGISTRATION_REQUIRED",
                            "You must have a confirmed registration to the main event before booking a session."
                    ));

            Optional<SessionBooking> existingBookingOpt = sessionBookingRepository
                    .findBySessionIdAndRegistrationId(sessionId, registration.getId());
            if (existingBookingOpt.isPresent()
                    && existingBookingOpt.get().getStatus() == SessionBookingStatus.CONFIRMED) {
                throw new ConflictException("ALREADY_BOOKED", "You have already booked this session.");
            }

            long confirmedCount = sessionBookingRepository.countBySessionIdAndStatus(
                    sessionId, SessionBookingStatus.CONFIRMED);
            if (confirmedCount >= session.getCapacity()) {
                throw new ConflictException("SESSION_FULL", "This session has reached maximum capacity.");
            }

            // Prevent overlapping session bookings for the same participant in the same event.
            List<SessionBooking> activeUserBookings = sessionBookingRepository
                    .findByRegistrationIdAndStatus(registration.getId(), SessionBookingStatus.CONFIRMED);
            for (SessionBooking other : activeUserBookings) {
                EventSession otherSession = other.getSession();
                if (!otherSession.getId().equals(sessionId)
                        && otherSession.getStatus() != SessionStatus.CANCELLED
                        && timesOverlap(session.getStartTime(), session.getEndTime(),
                        otherSession.getStartTime(), otherSession.getEndTime())) {
                    throw new ConflictException(
                            "SESSION_TIME_OVERLAP",
                            "This session overlaps with another session you already booked ("
                                    + otherSession.getTitle() + " " + otherSession.getStartTime()
                                    + "-" + otherSession.getEndTime() + ")."
                    );
                }
            }

            if (existingBookingOpt.isPresent()) {
                SessionBooking cancelled = existingBookingOpt.get();
                cancelled.setStatus(SessionBookingStatus.CONFIRMED);
                cancelled.setBookedAt(now.toInstant());
                sessionBookingRepository.saveAndFlush(cancelled);
            } else {
                SessionBooking booking = SessionBooking.builder()
                        .session(session)
                        .registration(registration)
                        .bookedAt(now.toInstant())
                        .status(SessionBookingStatus.CONFIRMED)
                        .build();
                sessionBookingRepository.saveAndFlush(booking);
            }

            long updatedCount = sessionBookingRepository.countBySessionIdAndStatus(
                    sessionId, SessionBookingStatus.CONFIRMED);
            eventPublisher.publishEvent(new NotificationCommand(
                    normalizedUserId,
                    eventId,
                    NotificationType.SESSION_BOOKED,
                    "Session booked: " + session.getTitle(),
                    "Your seat for session " + session.getTitle() + " (" + session.getStartTime() + "-" + session.getEndTime() + ") is confirmed.",
                    "/events/" + eventId + "/sessions",
                    "SESSION_BOOKED:" + sessionId + ":" + normalizedUserId + ":" + now.toInstant().toEpochMilli()
            ));
            return eventSessionMapper.toResponse(
                    session,
                    resolveEffectiveStatus(session, event, now),
                    updatedCount,
                    true
            );
        });
    }

    @Override
    public EventSessionResponse unbookSession(UUID sessionId, String userId) {
        String normalizedUserId = normalizeUserId(userId);
        UUID eventId = eventSessionRepository.findEventIdById(sessionId)
                .orElseThrow(() -> sessionNotFound(sessionId));

        return transactionTemplate.execute(status -> {
            Event event = eventRepository.findByIdForUpdate(eventId)
                    .orElseThrow(() -> eventNotFound(eventId));
            EventSession session = eventSessionRepository.findByIdForUpdate(sessionId)
                    .orElseThrow(() -> sessionNotFound(sessionId));

            ZonedDateTime now = currentDateTime();
            if (event.getStatus() == EventStatus.CANCELLED || session.getStatus() == SessionStatus.CANCELLED) {
                throw new ConflictException("SESSION_CANCELLED", "Cannot modify bookings for a cancelled session.");
            }
            if (resolveEffectiveStatus(session, event, now) == SessionStatus.COMPLETED
                    || hasSessionStarted(event, session, now)) {
                throw new ConflictException(
                        "CANCELLATION_NOT_ALLOWED",
                        "Cannot cancel a session booking after the session has started."
                );
            }

            Registration registration = registrationRepository.findByEventIdAndUserId(eventId, normalizedUserId)
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "BOOKING_NOT_FOUND",
                            "No session booking found for this user."
                    ));

            SessionBooking booking = sessionBookingRepository
                    .findBySessionIdAndRegistrationId(sessionId, registration.getId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "BOOKING_NOT_FOUND",
                            "No session booking found for this user."
                    ));

            if (booking.getStatus() == SessionBookingStatus.CANCELLED) {
                throw new ConflictException(
                        "BOOKING_ALREADY_CANCELLED",
                        "This session booking has already been cancelled."
                );
            }

            booking.setStatus(SessionBookingStatus.CANCELLED);
            sessionBookingRepository.saveAndFlush(booking);

            long updatedCount = sessionBookingRepository.countBySessionIdAndStatus(
                    sessionId, SessionBookingStatus.CONFIRMED);
            eventPublisher.publishEvent(new NotificationCommand(
                    normalizedUserId,
                    eventId,
                    NotificationType.SESSION_BOOKED,
                    "Session booked: " + session.getTitle(),
                    "Your seat for session " + session.getTitle() + " (" + session.getStartTime() + "-" + session.getEndTime() + ") is confirmed.",
                    "/events/" + eventId + "/sessions",
                    "SESSION_BOOKED:" + sessionId + ":" + normalizedUserId + ":" + now.toInstant().toEpochMilli()
            ));
            return eventSessionMapper.toResponse(
                    session,
                    resolveEffectiveStatus(session, event, now),
                    updatedCount,
                    false
            );
        });
    }

    @Override
    @Transactional(readOnly = true)
    public List<SessionBookingResponse> getMyEventProgram(UUID eventId, String userId) {
        if (!eventRepository.existsById(eventId)) {
            throw eventNotFound(eventId);
        }
        String normalizedUserId = normalizeUserId(userId);
        return sessionBookingRepository
                .findByEventIdAndUserIdAndStatus(eventId, normalizedUserId, SessionBookingStatus.CONFIRMED)
                .stream()
                .map(sessionBookingMapper::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<SessionBookingResponse> getMySessionBookings(String userId) {
        String normalizedUserId = normalizeUserId(userId);
        return sessionBookingRepository
                .findByUserIdAndStatusWithSessionAndEvent(normalizedUserId, SessionBookingStatus.CONFIRMED)
                .stream()
                .map(sessionBookingMapper::toResponse)
                .toList();
    }

    private void ensureEventMutableForSessions(Event event, ZonedDateTime now) {
        if (event.getStatus() == EventStatus.CANCELLED) {
            throw new ConflictException("EVENT_CANCELLED", "Cannot manage sessions of a cancelled event.");
        }
        if (event.getStatus() == EventStatus.POSTPONED) {
            throw new ConflictException("EVENT_POSTPONED", "Cannot manage sessions while the event is postponed.");
        }
        if (event.getStatus() == EventStatus.COMPLETED || hasEventStarted(event, now)) {
            throw new ConflictException(
                    "EVENT_ALREADY_STARTED",
                    "Cannot create or modify sessions for an event that has already started or completed."
            );
        }
    }

    private void ensureBookableState(Event event, EventSession session, ZonedDateTime now) {
        if (event.getStatus() == EventStatus.CANCELLED) {
            throw new ConflictException("EVENT_CANCELLED", "Cannot book a session of a cancelled event.");
        }
        if (event.getStatus() == EventStatus.POSTPONED) {
            throw new ConflictException("EVENT_POSTPONED", "Session bookings are suspended while the event is postponed.");
        }
        if (session.getStatus() == SessionStatus.CANCELLED) {
            throw new ConflictException("SESSION_CANCELLED", "Cannot book a cancelled session.");
        }
        if (resolveEffectiveStatus(session, event, now) == SessionStatus.COMPLETED) {
            throw new ConflictException("SESSION_COMPLETED", "Cannot book a completed session.");
        }
        if (hasSessionStarted(event, session, now)) {
            throw new ConflictException("SESSION_ALREADY_STARTED", "Cannot book a session after it has started.");
        }
    }

    private EventSessionRequest normalizeAndValidateRequest(EventSessionRequest request, Event event) {
        if (request == null) {
            throw new BusinessException("INVALID_REQUEST", "Session request body is required.");
        }
        if (request.getStartTime() == null || request.getEndTime() == null) {
            throw new BusinessException("INVALID_TIME_RANGE", "Session start time and end time are required.");
        }
        if (!request.getEndTime().isAfter(request.getStartTime())) {
            throw new BusinessException(
                    "INVALID_TIME_RANGE",
                    "Session end time must be strictly after start time."
            );
        }

        ParsedTimeRange eventRange = parseEventTimeRange(event.getTimeRange());
        if (request.getStartTime().isBefore(eventRange.startTime())
                || request.getEndTime().isAfter(eventRange.endTime())) {
            throw new BusinessException(
                    "SESSION_OUTSIDE_EVENT_HOURS",
                    "Session hours (" + request.getStartTime() + "-" + request.getEndTime()
                            + ") must fall within the event hours (" + event.getTimeRange() + ")."
            );
        }

        if (request.getCapacity() == null || request.getCapacity() < 1) {
            throw new BusinessException("INVALID_CAPACITY", "Session capacity must be at least 1.");
        }
        if (request.getCapacity() > event.getCapacity()) {
            throw new BusinessException(
                    "CAPACITY_EXCEEDS_EVENT",
                    "Session capacity (" + request.getCapacity()
                            + ") cannot exceed event capacity (" + event.getCapacity() + ")."
            );
        }

        String title = normalizeRequired(request.getTitle(), "Session title is required");
        String description = normalizeRequired(request.getDescription(), "Session description is required");
        String location = normalizeRequired(request.getLocation(), "Session location is required");
        String speaker = (request.getSpeaker() == null || request.getSpeaker().isBlank())
                ? null
                : request.getSpeaker().trim().replaceAll("\\s+", " ");

        return EventSessionRequest.builder()
                .title(title)
                .description(description)
                .type(request.getType())
                .startTime(request.getStartTime())
                .endTime(request.getEndTime())
                .location(location)
                .speaker(speaker)
                .capacity(request.getCapacity())
                .bookingRequired(request.getBookingRequired() != null ? request.getBookingRequired() : Boolean.TRUE)
                .build();
    }

    private void ensureNoLocationTimeConflict(
            UUID excludeSessionId,
            String location,
            LocalTime startTime,
            LocalTime endTime,
            List<EventSession> existingSessions
    ) {
        String normalizedLocation = normalizeVenue(location);
        for (EventSession other : existingSessions) {
            if (excludeSessionId != null && Objects.equals(other.getId(), excludeSessionId)) {
                continue;
            }
            if (other.getStatus() == SessionStatus.CANCELLED) {
                continue;
            }
            if (normalizeVenue(other.getLocation()).equals(normalizedLocation)
                    && timesOverlap(startTime, endTime, other.getStartTime(), other.getEndTime())) {
                throw new ConflictException(
                        "SESSION_LOCATION_CONFLICT",
                        "Another session (" + other.getTitle() + ") is already scheduled at '"
                                + other.getLocation() + "' during " + other.getStartTime()
                                + "-" + other.getEndTime() + "."
                );
            }
        }
    }

    private boolean timesOverlap(LocalTime startA, LocalTime endA, LocalTime startB, LocalTime endB) {
        return startA.isBefore(endB) && endA.isAfter(startB);
    }

    private SessionStatus resolveEffectiveStatus(EventSession session, Event event, ZonedDateTime now) {
        if (session.getStatus() == SessionStatus.CANCELLED || event.getStatus() == EventStatus.CANCELLED) {
            return SessionStatus.CANCELLED;
        }
        if (event.getStatus() == EventStatus.POSTPONED) {
            return SessionStatus.SCHEDULED;
        }
        if (event.getStatus() == EventStatus.COMPLETED) {
            return SessionStatus.COMPLETED;
        }
        LocalDate today = now.toLocalDate();
        if (event.getDate().isBefore(today)) {
            return SessionStatus.COMPLETED;
        }
        if (event.getDate().isEqual(today) && !now.toLocalTime().isBefore(session.getEndTime())) {
            return SessionStatus.COMPLETED;
        }
        return SessionStatus.SCHEDULED;
    }

    private boolean hasSessionStarted(Event event, EventSession session, ZonedDateTime now) {
        LocalDate today = now.toLocalDate();
        if (event.getDate().isBefore(today)) {
            return true;
        }
        if (event.getDate().isEqual(today)) {
            return !now.toLocalTime().isBefore(session.getStartTime());
        }
        return false;
    }

    private boolean hasEventStarted(Event event, ZonedDateTime now) {
        ParsedTimeRange range = parseEventTimeRange(event.getTimeRange());
        LocalDate today = now.toLocalDate();
        if (event.getDate().isBefore(today)) {
            return true;
        }
        if (event.getDate().isEqual(today)) {
            return !now.toLocalTime().isBefore(range.startTime());
        }
        return false;
    }

    private ParsedTimeRange parseEventTimeRange(String raw) {
        Matcher matcher = TIME_RANGE_PATTERN.matcher(raw.trim());
        if (!matcher.matches()) {
            throw new BusinessException("INVALID_TIME_RANGE", "Invalid event time range: " + raw);
        }
        LocalTime start = LocalTime.of(Integer.parseInt(matcher.group(1)), Integer.parseInt(matcher.group(2)));
        LocalTime end = LocalTime.of(Integer.parseInt(matcher.group(3)), Integer.parseInt(matcher.group(4)));
        return new ParsedTimeRange(start, end);
    }

    private String normalizeUserId(String userId) {
        if (userId == null || userId.isBlank()) {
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

    private String normalizeRequired(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new BusinessException("INVALID_REQUEST", message);
        }
        return value.trim().replaceAll("\\s+", " ");
    }

    private String normalizeVenue(String value) {
        return value == null ? "" : value.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    private ZonedDateTime currentDateTime() {
        ZoneId zoneId = ZoneId.of(timezone);
        return clock != null ? ZonedDateTime.now(clock).withZoneSameInstant(zoneId) : ZonedDateTime.now(zoneId);
    }

    void setClock(Clock clock) {
        this.clock = clock;
    }

    private ResourceNotFoundException eventNotFound(UUID eventId) {
        return new ResourceNotFoundException("EVENT_NOT_FOUND", "Event not found with id: " + eventId);
    }

    private ResourceNotFoundException sessionNotFound(UUID sessionId) {
        return new ResourceNotFoundException("SESSION_NOT_FOUND", "Session not found with id: " + sessionId);
    }

    private record ParsedTimeRange(LocalTime startTime, LocalTime endTime) {
    }
}
