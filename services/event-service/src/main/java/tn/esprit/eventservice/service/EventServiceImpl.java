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
import tn.esprit.eventservice.dto.EventRequest;
import tn.esprit.eventservice.dto.EventResponse;
import tn.esprit.eventservice.dto.PageResponse;
import tn.esprit.eventservice.entity.Event;
import tn.esprit.eventservice.entity.EventSession;
import tn.esprit.eventservice.enums.EventCategory;
import tn.esprit.eventservice.enums.EventStatus;
import tn.esprit.eventservice.enums.NotificationType;
import tn.esprit.eventservice.enums.RegistrationStatus;
import tn.esprit.eventservice.enums.SessionStatus;
import tn.esprit.eventservice.exception.BusinessException;
import tn.esprit.eventservice.exception.ConflictException;
import tn.esprit.eventservice.exception.ResourceNotFoundException;
import tn.esprit.eventservice.mapper.EventMapper;
import tn.esprit.eventservice.repository.EventHistoryRepository;
import tn.esprit.eventservice.repository.EventRepository;
import tn.esprit.eventservice.repository.EventSessionRepository;
import tn.esprit.eventservice.repository.FavoriteRepository;
import tn.esprit.eventservice.repository.EventSpecifications;
import tn.esprit.eventservice.repository.RegistrationRepository;
import tn.esprit.eventservice.repository.WaitingListRepository;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class EventServiceImpl implements IEventService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final Pattern TIME_RANGE_PATTERN =
            Pattern.compile("^([01]\\d|2[0-3]):([0-5]\\d)\\s*[–-]\\s*([01]\\d|2[0-3]):([0-5]\\d)$");
    private static final Sort DEFAULT_EVENT_SORT =
            Sort.by(Sort.Direction.ASC, "date").and(Sort.by(Sort.Direction.ASC, "id"));

    private final EventRepository eventRepository;
    private final RegistrationRepository registrationRepository;
    private final WaitingListRepository waitingListRepository;
    private final EventHistoryRepository eventHistoryRepository;
    private final EventSessionRepository eventSessionRepository;
    private final FavoriteRepository favoriteRepository;
    private final WaitingListAllocator waitingListAllocator;
    private final EventMapper eventMapper;
    private final ApplicationEventPublisher eventPublisher;

    @Value("${event.timezone:Africa/Tunis}")
    private String timezone = "Africa/Tunis";

    // Overridable in unit tests for deterministic date/time assertions.
    private Clock clock;

    @Override
    @Transactional
    public EventResponse createEvent(EventRequest request) {
        EventRequest normalized = normalizeAndValidateRequest(request);
        ParsedTimeRange timeRange = parseAndValidateTimeRange(normalized.getTimeRange());
        normalized.setTimeRange(timeRange.normalized());

        if (normalized.getStatus() == EventStatus.FULL
                || normalized.getStatus() == EventStatus.COMPLETED
                || normalized.getStatus() == EventStatus.CANCELLED
                || normalized.getStatus() == EventStatus.POSTPONED) {
            throw new BusinessException(
                    "INVALID_INITIAL_STATUS",
                    "A new event can only be created with status UPCOMING or REGISTRATION_OPEN."
            );
        }

        ensureNotInPast(normalized.getDate(), timeRange.startTime());

        Event event = eventMapper.toEntity(normalized);
        Event saved = eventRepository.save(event);
        return eventMapper.toResponse(saved, 0L, List.of());
    }

    @Override
    @Transactional
    public EventResponse updateEvent(UUID id, EventRequest request) {
        Event existing = eventRepository.findByIdForUpdate(id)
                .orElseThrow(() -> eventNotFound(id));

        if (existing.getStatus() == EventStatus.CANCELLED) {
            throw new ConflictException(
                    "EVENT_CANCELLED",
                    "A cancelled event cannot be modified or reopened."
            );
        }
        if (existing.getStatus() == EventStatus.COMPLETED || hasEventEnded(existing, currentDateTime())) {
            throw new ConflictException(
                    "EVENT_COMPLETED",
                    "A completed event cannot be modified."
            );
        }

        EventRequest normalized = normalizeAndValidateRequest(request);
        if (normalized.getStatus() == EventStatus.CANCELLED) {
            throw new BusinessException(
                    "INVALID_STATUS_TRANSITION",
                    "Use POST /api/v1/events/{id}/cancel to cancel an event."
            );
        }
        if (normalized.getStatus() == EventStatus.POSTPONED && existing.getStatus() != EventStatus.POSTPONED) {
            throw new BusinessException(
                    "INVALID_STATUS_TRANSITION",
                    "Use POST /api/v1/events/{id}/postpone to postpone an event."
            );
        }
        if (existing.getStatus() == EventStatus.POSTPONED && normalized.getStatus() != EventStatus.POSTPONED) {
            throw new BusinessException(
                    "INVALID_STATUS_TRANSITION",
                    "Use POST /api/v1/events/{id}/reschedule to reschedule and reopen a postponed event."
            );
        }
        ParsedTimeRange timeRange = parseAndValidateTimeRange(normalized.getTimeRange());
        normalized.setTimeRange(timeRange.normalized());

        ZonedDateTime now = currentDateTime();
        LocalDate today = now.toLocalDate();

        if (normalized.getStatus() == EventStatus.COMPLETED && normalized.getDate().isAfter(today)) {
            throw new BusinessException(
                    "INVALID_STATUS_TRANSITION",
                    "A future event cannot be marked as COMPLETED."
            );
        }

        if (normalized.getStatus() != EventStatus.COMPLETED) {
            ensureNotInPast(normalized.getDate(), timeRange.startTime());
        }

        long confirmedCount = registrationRepository.countByEventIdAndStatus(id, RegistrationStatus.CONFIRMED);
        long activeOffers = waitingListAllocator.countActiveOffers(id, now.toInstant());
        if (normalized.getCapacity() < confirmedCount) {
            throw new ConflictException(
                    "CAPACITY_BELOW_REGISTRATIONS",
                    "Event capacity cannot be less than confirmed registrations (" + confirmedCount + ")."
            );
        }

        List<EventSession> sessions = eventSessionRepository.findByEventIdForUpdate(id);
        for (EventSession session : sessions) {
            if (session.getStatus() == SessionStatus.CANCELLED) {
                continue;
            }
            if (normalized.getCapacity() < session.getCapacity()) {
                throw new ConflictException(
                        "CAPACITY_BELOW_SESSION_CAPACITY",
                        "Event capacity cannot be less than session '" + session.getTitle()
                                + "' capacity (" + session.getCapacity() + ")."
                );
            }
            if (session.getStartTime().isBefore(timeRange.startTime())
                    || session.getEndTime().isAfter(timeRange.endTime())) {
                throw new ConflictException(
                        "EVENT_TIME_CONFLICTS_WITH_SESSIONS",
                        "New event hours (" + timeRange.normalized() + ") are incompatible with session '"
                                + session.getTitle() + "' (" + session.getStartTime() + "-" + session.getEndTime() + ")."
                );
            }
        }

        EventStatus resolvedStatus = resolveUpdatedStatus(
                existing,
                normalized.getStatus(),
                confirmedCount,
                activeOffers,
                normalized.getCapacity()
        );
        normalized.setStatus(resolvedStatus);

        EventStatus previousStatus = existing.getStatus();
        eventMapper.updateEntity(existing, normalized);
        Event saved = eventRepository.save(existing);

        if (previousStatus == EventStatus.UPCOMING && saved.getStatus() == EventStatus.REGISTRATION_OPEN) {
            for (String favUserId : favoriteRepository.findUserIdsByEventId(id)) {
                eventPublisher.publishEvent(new NotificationCommand(
                        favUserId,
                        id,
                        NotificationType.FAVORITE_REGISTRATION_OPENED,
                        "Registration now open: " + saved.getTitle(),
                        "Registrations are now open for your favorite event " + saved.getTitle() + ".",
                        "/events/" + id,
                        "FAV_REG_OPEN:" + id + ":" + favUserId
                ));
            }
        }

        // Offer any newly available capacity to waiting list entries in FIFO order.
        if (saved.getStatus() != EventStatus.COMPLETED
                && saved.getStatus() != EventStatus.CANCELLED
                && saved.getStatus() != EventStatus.POSTPONED
                && !waitingListAllocator.hasEventStarted(saved, now)) {
            WaitingListAllocator.AllocationResult allocation = waitingListAllocator.expireAndAllocate(saved, now);
            activeOffers = allocation.activeOffers();
        }

        EventResponse response = eventMapper.toResponse(saved, confirmedCount, List.of());
        response.setStatus(resolveEffectiveStatus(saved, confirmedCount, activeOffers, now));
        return response;
    }

    @Override
    @Transactional
    public void deleteEvent(UUID id) {
        Event existing = eventRepository.findByIdForUpdate(id)
                .orElseThrow(() -> eventNotFound(id));

        boolean hasRegistrationHistory = !registrationRepository
                .findByEventId(id, PageRequest.of(0, 1))
                .isEmpty();

        if (hasRegistrationHistory) {
            throw new ConflictException(
                    "EVENT_HAS_REGISTRATIONS",
                    "Cannot delete an event that has existing registration history."
            );
        }
        if (waitingListRepository.existsByEventId(id)) {
            throw new ConflictException(
                    "EVENT_HAS_WAITING_LIST",
                    "Cannot delete an event that has existing waiting list history."
            );
        }
        if (eventHistoryRepository.existsByEventId(id)) {
            throw new ConflictException(
                    "EVENT_HAS_HISTORY",
                    "Cannot delete an event that has lifecycle history."
            );
        }
        if (eventSessionRepository.existsByEventId(id)) {
            throw new ConflictException(
                    "EVENT_HAS_SESSIONS",
                    "Cannot delete an event that has sessions."
            );
        }

        // Remove associated favorites within the same transaction when event deletion is permitted.
        favoriteRepository.deleteByEventId(id);
        eventRepository.deleteById(id);
    }

    @Override
    @Transactional(readOnly = true)
    public EventResponse getEventById(UUID id) {
        return getEventById(id, null);
    }

    @Override
    @Transactional(readOnly = true)
    public EventResponse getEventById(UUID id, String currentUserId) {
        Event event = eventRepository.findById(id)
                .orElseThrow(() -> eventNotFound(id));
        return toEventResponse(event, currentUserId, currentDateTime());
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<EventResponse> getAllEvents(
            String search,
            EventCategory category,
            EventStatus status,
            LocalDate date,
            int page,
            int pageSize
    ) {
        return getAllEvents(search, category, status, date, page, pageSize, null);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<EventResponse> getAllEvents(
            String search,
            EventCategory category,
            EventStatus status,
            LocalDate date,
            int page,
            int pageSize,
            String currentUserId
    ) {
        if (page < 1) {
            throw new BusinessException("INVALID_PAGINATION", "Page number must be greater than or equal to 1.");
        }
        if (pageSize < 1 || pageSize > MAX_PAGE_SIZE) {
            throw new BusinessException(
                    "INVALID_PAGINATION",
                    "Page size must be between 1 and " + MAX_PAGE_SIZE + "."
            );
        }

        String normalizedSearch = (search == null || search.isBlank()) ? null : search.trim();
        ZonedDateTime now = currentDateTime();

        // When no status filter is requested, paginate directly in the database.
        if (status == null) {
            Pageable pageable = PageRequest.of(page - 1, pageSize, DEFAULT_EVENT_SORT);
            Page<Event> springPage = eventRepository.findAll(
                    EventSpecifications.withFilters(category, null, date, normalizedSearch),
                    pageable
            );
            List<EventResponse> items = springPage.getContent().stream()
                    .map(event -> toEventResponse(event, currentUserId, now))
                    .toList();
            return PageResponse.from(springPage, items);
        }

        // When filtering by status, evaluate effective status without mutating the DB in readOnly mode.
        List<Event> candidates = eventRepository.findAll(
                EventSpecifications.withFilters(category, null, date, normalizedSearch),
                DEFAULT_EVENT_SORT
        );
        List<EventResponse> matching = candidates.stream()
                .map(event -> toEventResponse(event, currentUserId, now))
                .filter(response -> response.getStatus() == status)
                .toList();

        long total = matching.size();
        int totalPages = Math.max(1, (int) Math.ceil((double) total / pageSize));
        int fromIndex = (page - 1) * pageSize;
        List<EventResponse> pageItems = fromIndex >= matching.size()
                ? List.of()
                : matching.subList(fromIndex, Math.min(fromIndex + pageSize, matching.size()));

        return PageResponse.<EventResponse>builder()
                .items(new ArrayList<>(pageItems))
                .total(total)
                .page(page)
                .pageSize(pageSize)
                .totalPages(totalPages)
                .build();
    }

    private EventResponse toEventResponse(Event event, String currentUserId, ZonedDateTime now) {
        long confirmedCount = registrationRepository.countByEventIdAndStatus(
                event.getId(), RegistrationStatus.CONFIRMED
        );
        long activeOffers = waitingListAllocator.countActiveOffers(event.getId(), now.toInstant());
        List<String> visibleUserIds = resolveVisibleUserIds(event.getId(), currentUserId);
        EventResponse response = eventMapper.toResponse(event, confirmedCount, visibleUserIds);
        response.setStatus(resolveEffectiveStatus(event, confirmedCount, activeOffers, now));
        return response;
    }

    private EventStatus resolveEffectiveStatus(Event event, long confirmedCount, long activeOffers, ZonedDateTime now) {
        // CANCELLED and POSTPONED take strict priority over COMPLETED and FULL.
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
        Matcher matcher = event.getTimeRange() == null
                ? null
                : TIME_RANGE_PATTERN.matcher(event.getTimeRange().trim());
        if (matcher == null || !matcher.matches()) {
            return false;
        }
        LocalTime endTime = LocalTime.of(
                Integer.parseInt(matcher.group(3)),
                Integer.parseInt(matcher.group(4))
        );
        return !endTime.isAfter(now.toLocalTime());
    }

    /**
     * Never exposes the full list of participant identifiers publicly.
     * Returns an empty list for anonymous callers, or only the current caller's
     * identifier when they hold a CONFIRMED registration.
     */
    private List<String> resolveVisibleUserIds(UUID eventId, String currentUserId) {
        if (currentUserId == null || currentUserId.isBlank()) {
            return List.of();
        }
        String normalizedUserId = currentUserId.trim();
        return registrationRepository.findByEventIdAndUserId(eventId, normalizedUserId)
                .filter(registration -> registration.getStatus() == RegistrationStatus.CONFIRMED)
                .map(registration -> List.of(normalizedUserId))
                .orElseGet(List::of);
    }

    private EventStatus resolveUpdatedStatus(
            Event existing,
            EventStatus requestedStatus,
            long confirmedCount,
            long activeOffers,
            int newCapacity
    ) {
        if (requestedStatus == EventStatus.COMPLETED) {
            return EventStatus.COMPLETED;
        }
        if (confirmedCount + activeOffers >= newCapacity) {
            return EventStatus.FULL;
        }
        if (requestedStatus == EventStatus.FULL) {
            if (existing.getStatus() == EventStatus.FULL && newCapacity > existing.getCapacity()) {
                return EventStatus.REGISTRATION_OPEN;
            }
            throw new BusinessException(
                    "INVALID_STATUS_TRANSITION",
                    "Event cannot be marked FULL while spots remain available."
            );
        }
        return requestedStatus;
    }

    private EventRequest normalizeAndValidateRequest(EventRequest request) {
        if (request == null) {
            throw new BusinessException("INVALID_REQUEST", "Event request body is required.");
        }

        String title = requireLength(request.getTitle(), "title", 4, 200);
        if (request.getCategory() == null) {
            throw new BusinessException("INVALID_REQUEST", "Event category is required.");
        }
        if (request.getStatus() == null) {
            throw new BusinessException("INVALID_REQUEST", "Event status is required.");
        }
        if (request.getDate() == null) {
            throw new BusinessException("INVALID_REQUEST", "Event date is required.");
        }
        String timeRange = requireLength(request.getTimeRange(), "timeRange", 3, 50);
        String location = requireLength(request.getLocation(), "location", 3, 200);
        String city = requireLength(request.getCity(), "city", 2, 100);
        if (request.getCoordinates() != null && !request.getCoordinates().valid()) {
            throw new BusinessException("INVALID_COORDINATES", "Provide a latitude from -90 to 90 and a longitude from -180 to 180.");
        }
        if (request.getCapacity() == null || request.getCapacity() < 5) {
            throw new BusinessException("INVALID_CAPACITY", "Minimum capacity is 5 guests.");
        }
        String imageUrl = requireLength(request.getImageUrl(), "imageUrl", 1, 500);
        String description = requireMinLength(request.getDescription(), "description", 12);

        List<String> normalizedModels = new ArrayList<>();
        if (request.getFeaturedModels() != null) {
            for (String model : request.getFeaturedModels()) {
                if (model != null && !model.trim().isEmpty()) {
                    String trimmed = model.trim();
                    if (trimmed.length() < 2 || trimmed.length() > 120) {
                        throw new BusinessException(
                                "INVALID_FEATURED_MODEL",
                                "Each featured model must be between 2 and 120 characters."
                        );
                    }
                    normalizedModels.add(trimmed);
                }
            }
        }
        if (normalizedModels.isEmpty()) {
            throw new BusinessException("INVALID_FEATURED_MODELS", "At least one featured BMW model is required.");
        }

        return EventRequest.builder()
                .title(title)
                .category(request.getCategory())
                .status(request.getStatus())
                .date(request.getDate())
                .timeRange(timeRange)
                .location(location)
                .city(city)
                .coordinates(request.getCoordinates())
                .coordinatesSpecified(request.isCoordinatesSpecified())
                .capacity(request.getCapacity())
                .featuredModels(normalizedModels)
                .imageUrl(imageUrl)
                .description(description)
                .build();
    }

    private ParsedTimeRange parseAndValidateTimeRange(String rawTimeRange) {
        Matcher matcher = TIME_RANGE_PATTERN.matcher(rawTimeRange);
        if (!matcher.matches()) {
            throw new BusinessException(
                    "INVALID_TIME_RANGE",
                    "Event hours must follow the format HH:mm – HH:mm (or HH:mm - HH:mm)."
            );
        }

        LocalTime startTime = LocalTime.of(
                Integer.parseInt(matcher.group(1)),
                Integer.parseInt(matcher.group(2))
        );
        LocalTime endTime = LocalTime.of(
                Integer.parseInt(matcher.group(3)),
                Integer.parseInt(matcher.group(4))
        );

        if (!endTime.isAfter(startTime)) {
            throw new BusinessException(
                    "INVALID_TIME_RANGE",
                    "Event end time must be after start time (single-day events only)."
            );
        }

        String formatted = String.format("%s – %s", startTime, endTime);
        return new ParsedTimeRange(startTime, endTime, formatted);
    }

    private void ensureNotInPast(LocalDate date, LocalTime startTime) {
        ZonedDateTime now = currentDateTime();
        LocalDate today = now.toLocalDate();

        if (date.isBefore(today)) {
            throw new BusinessException("EVENT_IN_PAST", "Event date cannot be in the past.");
        }
        if (date.isEqual(today) && !startTime.isAfter(now.toLocalTime())) {
            throw new BusinessException("EVENT_IN_PAST", "Event start time cannot be in the past.");
        }
    }

    private ZonedDateTime currentDateTime() {
        ZoneId zoneId = resolveZoneId();
        Clock effectiveClock = this.clock != null ? this.clock : Clock.system(zoneId);
        return ZonedDateTime.now(effectiveClock).withZoneSameInstant(zoneId);
    }

    private ZoneId resolveZoneId() {
        return ZoneId.of(timezone != null && !timezone.isBlank() ? timezone.trim() : "Africa/Tunis");
    }

    private String requireLength(String raw, String field, int min, int max) {
        if (raw == null || raw.trim().isEmpty()) {
            throw new BusinessException("INVALID_REQUEST", "Field '" + field + "' is required.");
        }
        String trimmed = raw.trim();
        if (trimmed.length() < min || trimmed.length() > max) {
            throw new BusinessException(
                    "INVALID_REQUEST",
                    "Field '" + field + "' must be between " + min + " and " + max + " characters."
            );
        }
        return trimmed;
    }

    private String requireMinLength(String raw, String field, int min) {
        if (raw == null || raw.trim().isEmpty()) {
            throw new BusinessException("INVALID_REQUEST", "Field '" + field + "' is required.");
        }
        String trimmed = raw.trim();
        if (trimmed.length() < min) {
            throw new BusinessException(
                    "INVALID_REQUEST",
                    "Field '" + field + "' must be at least " + min + " characters."
            );
        }
        return trimmed;
    }

    private ResourceNotFoundException eventNotFound(UUID id) {
        return new ResourceNotFoundException("EVENT_NOT_FOUND", "Event not found: " + id);
    }

    void setClock(Clock clock) {
        this.clock = clock;
    }

    private record ParsedTimeRange(LocalTime startTime, LocalTime endTime, String normalized) {
    }
}
