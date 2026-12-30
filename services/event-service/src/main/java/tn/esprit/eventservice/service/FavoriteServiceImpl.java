package tn.esprit.eventservice.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.eventservice.dto.EventResponse;
import tn.esprit.eventservice.dto.FavoriteCountResponse;
import tn.esprit.eventservice.dto.FavoriteResponse;
import tn.esprit.eventservice.dto.FavoriteStatusResponse;
import tn.esprit.eventservice.dto.PageResponse;
import tn.esprit.eventservice.entity.Event;
import tn.esprit.eventservice.entity.Favorite;
import tn.esprit.eventservice.enums.EventCategory;
import tn.esprit.eventservice.enums.EventStatus;
import tn.esprit.eventservice.enums.RegistrationStatus;
import tn.esprit.eventservice.exception.BusinessException;
import tn.esprit.eventservice.exception.ConflictException;
import tn.esprit.eventservice.exception.ResourceNotFoundException;
import tn.esprit.eventservice.mapper.EventMapper;
import tn.esprit.eventservice.mapper.FavoriteMapper;
import tn.esprit.eventservice.repository.EventRepository;
import tn.esprit.eventservice.repository.FavoriteRepository;
import tn.esprit.eventservice.repository.RegistrationRepository;
import tn.esprit.eventservice.repository.WaitingListRepository;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class FavoriteServiceImpl implements IFavoriteService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_USER_ID_LENGTH = 64;
    private static final Pattern TIME_RANGE_PATTERN =
            Pattern.compile("^([01]\\d|2[0-3]):([0-5]\\d)\\s*[–-]\\s*([01]\\d|2[0-3]):([0-5]\\d)$");

    private final EventRepository eventRepository;
    private final FavoriteRepository favoriteRepository;
    private final RegistrationRepository registrationRepository;
    private final WaitingListRepository waitingListRepository;
    private final WaitingListAllocator waitingListAllocator;
    private final EventMapper eventMapper;
    private final FavoriteMapper favoriteMapper;

    @Override
    @Transactional
    public AddFavoriteResult addFavorite(UUID eventId, String userId) {
        String normalizedUserId = normalizeUserId(userId);
        // Lock Event to serialize with lifecycle changes, deletion, and concurrent duplicate inserts.
        Event event = eventRepository.findByIdForUpdate(eventId)
                .orElseThrow(() -> eventNotFound(eventId));

        ZonedDateTime now = waitingListAllocator.currentDateTime();
        Instant nowInstant = now.toInstant();

        Optional<Favorite> existingOpt = favoriteRepository.findByEventIdAndUserId(eventId, normalizedUserId);
        if (existingOpt.isPresent()) {
            EventResponse eventResponse = buildSingleEventResponse(event, normalizedUserId, now);
            return new AddFavoriteResult(favoriteMapper.toResponse(existingOpt.get(), eventResponse), false);
        }

        long confirmedCount = registrationRepository.countByEventIdAndStatus(eventId, RegistrationStatus.CONFIRMED);
        long activeOffers = waitingListAllocator.countActiveOffers(eventId, nowInstant);
        EventStatus effectiveStatus = resolveEffectiveStatus(event, confirmedCount, activeOffers, now);

        if (effectiveStatus == EventStatus.CANCELLED) {
            throw new ConflictException(
                    "EVENT_CANCELLED",
                    "Cannot add a cancelled event to favorites."
            );
        }
        if (effectiveStatus == EventStatus.COMPLETED) {
            throw new ConflictException(
                    "EVENT_COMPLETED",
                    "Cannot add a completed event to favorites."
            );
        }

        Favorite saved = favoriteRepository.saveAndFlush(Favorite.builder()
                .event(event)
                .userId(normalizedUserId)
                .createdAt(nowInstant)
                .build());

        EventResponse eventResponse = buildSingleEventResponse(event, normalizedUserId, now, confirmedCount, activeOffers);
        return new AddFavoriteResult(favoriteMapper.toResponse(saved, eventResponse), true);
    }

    @Override
    @Transactional
    public void removeFavorite(UUID eventId, String userId) {
        String normalizedUserId = normalizeUserId(userId);
        if (!eventRepository.findByIdForUpdate(eventId).isPresent()) {
            throw eventNotFound(eventId);
        }
        favoriteRepository.findByEventIdAndUserId(eventId, normalizedUserId)
                .ifPresent(favoriteRepository::delete);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<FavoriteResponse> getMyFavorites(
            String userId,
            String search,
            EventCategory category,
            EventStatus status,
            String sortBy,
            int page,
            int pageSize
    ) {
        String normalizedUserId = normalizeUserId(userId);
        if (page < 1) {
            throw new BusinessException("INVALID_PAGINATION", "Page number must be greater than or equal to 1.");
        }
        if (pageSize < 1 || pageSize > MAX_PAGE_SIZE) {
            throw new BusinessException(
                    "INVALID_PAGINATION",
                    "Page size must be between 1 and " + MAX_PAGE_SIZE + "."
            );
        }

        List<Favorite> favorites = favoriteRepository.findAllByUserIdWithEventAndModels(normalizedUserId);
        if (favorites.isEmpty()) {
            return PageResponse.<FavoriteResponse>builder()
                    .items(new ArrayList<>())
                    .total(0)
                    .page(page)
                    .pageSize(pageSize)
                    .totalPages(1)
                    .build();
        }

        ZonedDateTime now = waitingListAllocator.currentDateTime();
        Instant nowInstant = now.toInstant();
        List<UUID> eventIds = favorites.stream().map(f -> f.getEvent().getId()).distinct().toList();

        // Batch fetch counts and caller's confirmed registrations to completely avoid N+1 queries.
        Map<UUID, Long> confirmedCounts = toCountMap(registrationRepository.countConfirmedByEventIds(eventIds));
        Map<UUID, Long> activeOfferCounts = toCountMap(waitingListRepository.countActiveOffersByEventIds(eventIds, nowInstant));
        Set<UUID> callerConfirmedEventIds = new HashSet<>(
                registrationRepository.findConfirmedEventIdsByUserIdAndEventIds(normalizedUserId, eventIds)
        );

        String normalizedSearch = (search == null || search.isBlank()) ? null : search.trim().toLowerCase(Locale.ROOT);

        List<FavoriteResponse> filtered = favorites.stream()
                .map(fav -> {
                    Event event = fav.getEvent();
                    long confirmed = confirmedCounts.getOrDefault(event.getId(), 0L);
                    long offers = activeOfferCounts.getOrDefault(event.getId(), 0L);
                    List<String> visibleIds = callerConfirmedEventIds.contains(event.getId())
                            ? List.of(normalizedUserId)
                            : List.of();
                    EventResponse eventResp = eventMapper.toResponse(event, confirmed, visibleIds);
                    eventResp.setStatus(resolveEffectiveStatus(event, confirmed, offers, now));
                    return favoriteMapper.toResponse(fav, eventResp);
                })
                .filter(item -> category == null || item.getEvent().getCategory() == category)
                .filter(item -> status == null || item.getEvent().getStatus() == status)
                .filter(item -> matchesSearch(item.getEvent(), normalizedSearch))
                .sorted(resolveComparator(sortBy))
                .toList();

        long total = filtered.size();
        int totalPages = Math.max(1, (int) Math.ceil((double) total / pageSize));
        int fromIndex = (page - 1) * pageSize;
        List<FavoriteResponse> pageItems = fromIndex >= filtered.size()
                ? List.of()
                : filtered.subList(fromIndex, Math.min(fromIndex + pageSize, filtered.size()));

        return PageResponse.<FavoriteResponse>builder()
                .items(new ArrayList<>(pageItems))
                .total(total)
                .page(page)
                .pageSize(pageSize)
                .totalPages(totalPages)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public FavoriteStatusResponse getFavoriteStatus(UUID eventId, String userId) {
        String normalizedUserId = normalizeUserId(userId);
        if (!eventRepository.existsById(eventId)) {
            throw eventNotFound(eventId);
        }
        return favoriteRepository.findByEventIdAndUserId(eventId, normalizedUserId)
                .map(fav -> FavoriteStatusResponse.builder()
                        .eventId(eventId)
                        .favorited(true)
                        .favoriteId(fav.getId())
                        .createdAt(fav.getCreatedAt())
                        .build())
                .orElseGet(() -> FavoriteStatusResponse.builder()
                        .eventId(eventId)
                        .favorited(false)
                        .build());
    }

    @Override
    @Transactional(readOnly = true)
    public FavoriteCountResponse getFavoriteCount(UUID eventId) {
        if (!eventRepository.existsById(eventId)) {
            throw eventNotFound(eventId);
        }
        long count = favoriteRepository.countByEventId(eventId);
        return FavoriteCountResponse.builder()
                .eventId(eventId)
                .count(count)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public List<UUID> getMyFavoriteEventIds(String userId) {
        String normalizedUserId = normalizeUserId(userId);
        return favoriteRepository.findEventIdsByUserId(normalizedUserId);
    }

    private EventResponse buildSingleEventResponse(Event event, String userId, ZonedDateTime now) {
        long confirmedCount = registrationRepository.countByEventIdAndStatus(event.getId(), RegistrationStatus.CONFIRMED);
        long activeOffers = waitingListAllocator.countActiveOffers(event.getId(), now.toInstant());
        return buildSingleEventResponse(event, userId, now, confirmedCount, activeOffers);
    }

    private EventResponse buildSingleEventResponse(
            Event event,
            String userId,
            ZonedDateTime now,
            long confirmedCount,
            long activeOffers
    ) {
        List<String> visibleUserIds = registrationRepository.findByEventIdAndUserId(event.getId(), userId)
                .filter(reg -> reg.getStatus() == RegistrationStatus.CONFIRMED)
                .map(reg -> List.of(userId))
                .orElseGet(List::of);
        EventResponse response = eventMapper.toResponse(event, confirmedCount, visibleUserIds);
        response.setStatus(resolveEffectiveStatus(event, confirmedCount, activeOffers, now));
        return response;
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
        if (event.getTimeRange() == null) {
            return false;
        }
        Matcher matcher = TIME_RANGE_PATTERN.matcher(event.getTimeRange().trim());
        if (!matcher.matches()) {
            return false;
        }
        LocalTime endTime = LocalTime.of(Integer.parseInt(matcher.group(3)), Integer.parseInt(matcher.group(4)));
        return !endTime.isAfter(now.toLocalTime());
    }

    private boolean matchesSearch(EventResponse event, String normalizedSearch) {
        if (normalizedSearch == null) {
            return true;
        }
        return containsIgnoreCase(event.getTitle(), normalizedSearch)
                || containsIgnoreCase(event.getCity(), normalizedSearch)
                || containsIgnoreCase(event.getLocation(), normalizedSearch);
    }

    private boolean containsIgnoreCase(String value, String needleLower) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(needleLower);
    }

    private Comparator<FavoriteResponse> resolveComparator(String sortBy) {
        String key = sortBy == null || sortBy.isBlank() ? "createdat_desc" : sortBy.trim().toLowerCase(Locale.ROOT);
        return switch (key) {
            case "createdat", "createdat_desc" -> Comparator
                    .comparing(FavoriteResponse::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder()))
                    .thenComparing(FavoriteResponse::getId, Comparator.nullsLast(Comparator.naturalOrder()));
            case "createdat_asc" -> Comparator
                    .comparing(FavoriteResponse::getCreatedAt, Comparator.nullsLast(Comparator.naturalOrder()))
                    .thenComparing(FavoriteResponse::getId, Comparator.nullsLast(Comparator.naturalOrder()));
            case "eventdate", "eventdate_asc" -> Comparator
                    .comparing((FavoriteResponse r) -> r.getEvent().getDate(), Comparator.nullsLast(Comparator.naturalOrder()))
                    .thenComparing(r -> r.getEvent().getId(), Comparator.nullsLast(Comparator.naturalOrder()));
            case "eventdate_desc" -> Comparator
                    .comparing((FavoriteResponse r) -> r.getEvent().getDate(), Comparator.nullsLast(Comparator.reverseOrder()))
                    .thenComparing(r -> r.getEvent().getId(), Comparator.nullsLast(Comparator.naturalOrder()));
            default -> throw new BusinessException(
                    "INVALID_PARAMETER",
                    "Invalid value for parameter 'sortBy'. Allowed values: createdAt, createdAt_asc, createdAt_desc, eventDate, eventDate_asc, eventDate_desc."
            );
        };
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

    private ResourceNotFoundException eventNotFound(UUID eventId) {
        return new ResourceNotFoundException("EVENT_NOT_FOUND", "Event not found: " + eventId);
    }
}
