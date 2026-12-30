package tn.esprit.eventservice.service;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.eventservice.dto.CalendarConflictRequest;
import tn.esprit.eventservice.dto.CalendarConflictResponse;
import tn.esprit.eventservice.dto.CalendarEventResponse;
import tn.esprit.eventservice.entity.Event;
import tn.esprit.eventservice.enums.CalendarScope;
import tn.esprit.eventservice.enums.EventCategory;
import tn.esprit.eventservice.enums.EventStatus;
import tn.esprit.eventservice.exception.BusinessException;
import tn.esprit.eventservice.repository.EventRepository;
import tn.esprit.eventservice.repository.FavoriteRepository;
import tn.esprit.eventservice.repository.RegistrationRepository;
import tn.esprit.eventservice.repository.WaitingListRepository;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class CalendarServiceImpl implements ICalendarService {

    private static final long MAX_RANGE_DAYS_INCLUSIVE = 366L;
    private static final int MAX_USER_ID_LENGTH = 64;
    private static final Pattern TIME_RANGE_PATTERN =
            Pattern.compile("^([01]\\d|2[0-3]):([0-5]\\d)\\s*[–-]\\s*([01]\\d|2[0-3]):([0-5]\\d)$");
    private static final Pattern MULTI_SPACE = Pattern.compile("\\s+");

    private final EventRepository eventRepository;
    private final RegistrationRepository registrationRepository;
    private final WaitingListRepository waitingListRepository;
    private final FavoriteRepository favoriteRepository;

    @Value("${event.timezone:Africa/Tunis}")
    private String timezone = "Africa/Tunis";

    // Overridable in unit tests for deterministic date/time behavior.
    private Clock clock;

    @Override
    @Transactional(readOnly = true)
    public List<CalendarEventResponse> getCalendarEvents(
            LocalDate startDate,
            LocalDate endDate,
            EventCategory category,
            EventStatus status,
            String search,
            CalendarScope scope,
            String userId
    ) {
        validateDateRange(startDate, endDate);
        CalendarScope effectiveScope = scope != null ? scope : CalendarScope.ALL;
        String normalizedUserId = resolveUserIdForScope(effectiveScope, userId);

        List<Event> events = eventRepository.findByDateBetweenOrderByDateAscIdAsc(startDate, endDate);
        if (events.isEmpty()) {
            return List.of();
        }

        ZoneId zoneId = resolveZoneId();
        ZonedDateTime now = currentDateTime(zoneId);
        Instant nowInstant = now.toInstant();
        List<UUID> eventIds = events.stream().map(Event::getId).toList();

        // Batch fetch counts and caller-specific sets to eliminate N+1 queries.
        Map<UUID, Long> confirmedCounts = toCountMap(registrationRepository.countConfirmedByEventIds(eventIds));
        Map<UUID, Long> reservedCounts = toCountMap(waitingListRepository.countActiveOffersByEventIds(eventIds, nowInstant));

        Set<UUID> registeredEventIds = new HashSet<>();
        Set<UUID> favoriteEventIds = new HashSet<>();
        if (normalizedUserId != null) {
            registeredEventIds.addAll(
                    registrationRepository.findConfirmedEventIdsByUserIdAndEventIds(normalizedUserId, eventIds)
            );
            favoriteEventIds.addAll(favoriteRepository.findEventIdsByUserId(normalizedUserId));
        }

        String normalizedSearch = (search == null || search.isBlank()) ? null : search.trim().toLowerCase(Locale.ROOT);

        return events.stream()
                .map(event -> buildCalendarResponse(
                        event,
                        zoneId,
                        now,
                        confirmedCounts.getOrDefault(event.getId(), 0L),
                        reservedCounts.getOrDefault(event.getId(), 0L),
                        favoriteEventIds.contains(event.getId()),
                        registeredEventIds.contains(event.getId())
                ))
                .filter(item -> matchesScope(item, effectiveScope))
                .filter(item -> category == null || item.getCategory() == category)
                .filter(item -> status == null || item.getStatus() == status)
                .filter(item -> matchesSearch(item, normalizedSearch))
                .sorted(Comparator.comparing(CalendarEventResponse::getStartDateTime, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(CalendarEventResponse::getId, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public CalendarConflictResponse detectConflicts(CalendarConflictRequest request) {
        if (request == null) {
            throw new BusinessException("INVALID_REQUEST", "Conflict detection request body is required.");
        }
        if (request.getDate() == null) {
            throw new BusinessException("INVALID_REQUEST", "Event date is required.");
        }
        ParsedTimeRange reqRange = parseTimeRange(request.getTimeRange());
        String normCity = normalizeVenueToken(request.getCity());
        String normLocation = normalizeVenueToken(request.getLocation());
        if (normCity.isEmpty() || normLocation.isEmpty()) {
            throw new BusinessException("INVALID_REQUEST", "City and location are required.");
        }

        List<Event> sameDayEvents = eventRepository.findByDate(request.getDate());
        List<CalendarConflictResponse.ConflictingEventSummary> conflicts = new ArrayList<>();

        for (Event candidate : sameDayEvents) {
            if (request.getExcludeEventId() != null && Objects.equals(candidate.getId(), request.getExcludeEventId())) {
                continue;
            }
            if (candidate.getStatus() == EventStatus.CANCELLED || candidate.getStatus() == EventStatus.POSTPONED) {
                continue;
            }
            if (!normalizeVenueToken(candidate.getCity()).equals(normCity)
                    || !normalizeVenueToken(candidate.getLocation()).equals(normLocation)) {
                continue;
            }
            ParsedTimeRange candidateRange = tryParseTimeRange(candidate.getTimeRange());
            if (candidateRange == null) {
                continue;
            }
            // Consecutive ranges [10:00, 12:00] and [12:00, 14:00] do NOT overlap.
            boolean overlaps = candidateRange.start().isBefore(reqRange.end())
                    && reqRange.start().isBefore(candidateRange.end());
            if (overlaps) {
                conflicts.add(CalendarConflictResponse.ConflictingEventSummary.builder()
                        .id(candidate.getId())
                        .title(candidate.getTitle())
                        .category(candidate.getCategory())
                        .status(candidate.getStatus())
                        .date(candidate.getDate())
                        .timeRange(candidate.getTimeRange())
                        .location(candidate.getLocation())
                        .city(candidate.getCity())
                        .build());
            }
        }

        conflicts.sort(Comparator.comparing(CalendarConflictResponse.ConflictingEventSummary::getTimeRange)
                .thenComparing(CalendarConflictResponse.ConflictingEventSummary::getId));

        return CalendarConflictResponse.builder()
                .hasConflicts(!conflicts.isEmpty())
                .conflictCount(conflicts.size())
                .conflicts(conflicts)
                .build();
    }

    public void validateDateRange(LocalDate startDate, LocalDate endDate) {
        if (startDate == null || endDate == null) {
            throw new BusinessException("INVALID_DATE_RANGE", "Both startDate and endDate are required.");
        }
        if (endDate.isBefore(startDate)) {
            throw new BusinessException("INVALID_DATE_RANGE", "endDate must be on or after startDate.");
        }
        long daysInclusive = ChronoUnit.DAYS.between(startDate, endDate) + 1;
        if (daysInclusive > MAX_RANGE_DAYS_INCLUSIVE) {
            throw new BusinessException(
                    "INVALID_DATE_RANGE",
                    "Date range must not exceed " + MAX_RANGE_DAYS_INCLUSIVE + " days."
            );
        }
    }

    public ParsedTimeRange parseTimeRange(String rawTimeRange) {
        if (rawTimeRange == null || rawTimeRange.trim().isEmpty()) {
            throw new BusinessException("INVALID_TIME_RANGE", "Event hours are required.");
        }
        ParsedTimeRange parsed = tryParseTimeRange(rawTimeRange);
        if (parsed == null) {
            throw new BusinessException(
                    "INVALID_TIME_RANGE",
                    "Event hours must follow the format HH:mm – HH:mm (or HH:mm - HH:mm) with end time after start time."
            );
        }
        return parsed;
    }

    private ParsedTimeRange tryParseTimeRange(String rawTimeRange) {
        if (rawTimeRange == null) {
            return null;
        }
        Matcher matcher = TIME_RANGE_PATTERN.matcher(rawTimeRange.trim());
        if (!matcher.matches()) {
            return null;
        }
        LocalTime start = LocalTime.of(Integer.parseInt(matcher.group(1)), Integer.parseInt(matcher.group(2)));
        LocalTime end = LocalTime.of(Integer.parseInt(matcher.group(3)), Integer.parseInt(matcher.group(4)));
        if (!end.isAfter(start)) {
            return null;
        }
        return new ParsedTimeRange(start, end);
    }

    private CalendarEventResponse buildCalendarResponse(
            Event event,
            ZoneId zoneId,
            ZonedDateTime now,
            long registeredCount,
            long reservedCount,
            boolean isFavorite,
            boolean isRegistered
    ) {
        ParsedTimeRange range = tryParseTimeRange(event.getTimeRange());
        OffsetDateTime startDateTime = range != null && event.getDate() != null
                ? ZonedDateTime.of(event.getDate(), range.start(), zoneId).toOffsetDateTime()
                : null;
        OffsetDateTime endDateTime = range != null && event.getDate() != null
                ? ZonedDateTime.of(event.getDate(), range.end(), zoneId).toOffsetDateTime()
                : null;

        EventStatus effectiveStatus = resolveEffectiveStatus(event, registeredCount, reservedCount, range, now);
        long availableSpots = (effectiveStatus == EventStatus.CANCELLED
                || effectiveStatus == EventStatus.COMPLETED
                || effectiveStatus == EventStatus.POSTPONED)
                ? 0L
                : Math.max(0L, event.getCapacity() - registeredCount - reservedCount);

        return CalendarEventResponse.builder()
                .id(event.getId())
                .title(event.getTitle())
                .category(event.getCategory())
                .status(effectiveStatus)
                .startDateTime(startDateTime)
                .endDateTime(endDateTime)
                .location(event.getLocation())
                .city(event.getCity())
                .capacity(event.getCapacity())
                .registeredCount(registeredCount)
                .reservedCount(reservedCount)
                .availableSpots(availableSpots)
                .favorite(isFavorite)
                .registered(isRegistered)
                .imageUrl(event.getImageUrl())
                .build();
    }

    private EventStatus resolveEffectiveStatus(
            Event event,
            long confirmedCount,
            long reservedCount,
            ParsedTimeRange range,
            ZonedDateTime now
    ) {
        if (event.getStatus() == EventStatus.CANCELLED) {
            return EventStatus.CANCELLED;
        }
        if (event.getStatus() == EventStatus.POSTPONED) {
            return EventStatus.POSTPONED;
        }
        if (event.getStatus() == EventStatus.COMPLETED || hasEventEnded(event.getDate(), range, now)) {
            return EventStatus.COMPLETED;
        }
        if (confirmedCount + reservedCount >= event.getCapacity()) {
            return EventStatus.FULL;
        }
        if (event.getStatus() == EventStatus.FULL) {
            return EventStatus.REGISTRATION_OPEN;
        }
        return event.getStatus();
    }

    private boolean hasEventEnded(LocalDate date, ParsedTimeRange range, ZonedDateTime now) {
        if (date == null) {
            return false;
        }
        LocalDate today = now.toLocalDate();
        if (date.isBefore(today)) {
            return true;
        }
        if (date.isAfter(today)) {
            return false;
        }
        return range != null && !range.end().isAfter(now.toLocalTime());
    }

    private boolean matchesScope(CalendarEventResponse item, CalendarScope scope) {
        return switch (scope) {
            case ALL -> true;
            case REGISTERED -> item.isRegistered();
            case FAVORITES -> item.isFavorite();
        };
    }

    private boolean matchesSearch(CalendarEventResponse item, String needleLower) {
        if (needleLower == null) {
            return true;
        }
        return containsIgnoreCase(item.getTitle(), needleLower)
                || containsIgnoreCase(item.getCity(), needleLower)
                || containsIgnoreCase(item.getLocation(), needleLower);
    }

    private boolean containsIgnoreCase(String value, String needleLower) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(needleLower);
    }

    private String normalizeVenueToken(String raw) {
        if (raw == null) {
            return "";
        }
        return MULTI_SPACE.matcher(raw.trim().toLowerCase(Locale.ROOT)).replaceAll(" ");
    }

    private String resolveUserIdForScope(CalendarScope scope, String userId) {
        if (userId == null || userId.trim().isEmpty()) {
            if (scope == CalendarScope.REGISTERED || scope == CalendarScope.FAVORITES) {
                throw new BusinessException(
                        "INVALID_USER_ID",
                        "userId is required for scope " + scope.name() + "."
                );
            }
            return null;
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

    private Map<UUID, Long> toCountMap(List<Object[]> rows) {
        Map<UUID, Long> map = new HashMap<>();
        if (rows != null) {
            for (Object[] row : rows) {
                map.put((UUID) row[0], ((Number) row[1]).longValue());
            }
        }
        return map;
    }

    private ZoneId resolveZoneId() {
        return ZoneId.of(timezone != null && !timezone.isBlank() ? timezone.trim() : "Africa/Tunis");
    }

    private ZonedDateTime currentDateTime(ZoneId zoneId) {
        Clock effectiveClock = this.clock != null ? this.clock : Clock.system(zoneId);
        return ZonedDateTime.now(effectiveClock).withZoneSameInstant(zoneId);
    }

    void setClock(Clock clock) {
        this.clock = clock;
    }

    public record ParsedTimeRange(LocalTime start, LocalTime end) {
    }
}
