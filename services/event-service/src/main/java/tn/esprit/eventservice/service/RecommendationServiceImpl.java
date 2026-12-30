package tn.esprit.eventservice.service;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.eventservice.config.RecommendationProperties;
import tn.esprit.eventservice.dto.EventResponse;
import tn.esprit.eventservice.dto.RecommendationResponse;
import tn.esprit.eventservice.dto.UserPreferenceResponse;
import tn.esprit.eventservice.entity.Event;
import tn.esprit.eventservice.entity.EventFeedback;
import tn.esprit.eventservice.entity.Favorite;
import tn.esprit.eventservice.entity.Registration;
import tn.esprit.eventservice.enums.EventCategory;
import tn.esprit.eventservice.enums.EventStatus;
import tn.esprit.eventservice.enums.SentimentType;
import tn.esprit.eventservice.exception.BusinessException;
import tn.esprit.eventservice.exception.ResourceNotFoundException;
import tn.esprit.eventservice.mapper.EventMapper;
import tn.esprit.eventservice.repository.EventFeedbackRepository;
import tn.esprit.eventservice.repository.EventRepository;
import tn.esprit.eventservice.repository.FavoriteRepository;
import tn.esprit.eventservice.repository.RegistrationRepository;
import tn.esprit.eventservice.repository.WaitingListRepository;
import tn.esprit.eventservice.service.RecommendationScoringService.EventSignals;
import tn.esprit.eventservice.service.RecommendationScoringService.ScoredEvent;
import tn.esprit.eventservice.service.RecommendationScoringService.UserProfile;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class RecommendationServiceImpl implements IRecommendationService {

    private static final int MAX_LIMIT = 50;
    private static final int MAX_USER_ID_LENGTH = 64;
    private static final Pattern TIME_RANGE_PATTERN =
            Pattern.compile("^([01]\\d|2[0-3]):([0-5]\\d)\\s*[–-]\\s*([01]\\d|2[0-3]):([0-5]\\d)$");
    private static final List<EventStatus> CANDIDATE_STATUSES =
            List.of(EventStatus.UPCOMING, EventStatus.REGISTRATION_OPEN);

    private final EventRepository eventRepository;
    private final FavoriteRepository favoriteRepository;
    private final RegistrationRepository registrationRepository;
    private final WaitingListRepository waitingListRepository;
    private final EventFeedbackRepository eventFeedbackRepository;
    private final RecommendationScoringService scoringService;
    private final RecommendationProperties properties;
    private final EventMapper eventMapper;

    @Value("${event.timezone:Africa/Tunis}")
    private String timezone = "Africa/Tunis";

    private Clock clock;

    @Override
    @Transactional(readOnly = true)
    public List<RecommendationResponse> getPersonalizedRecommendations(
            String userId,
            int limit,
            EventCategory category,
            String city,
            LocalDate startDate,
            LocalDate endDate
    ) {
        int validatedLimit = validateLimit(limit);
        validateDateRange(startDate, endDate);
        String normalizedUserId = normalizeOptionalUserId(userId);
        String normalizedCityFilter = (city == null || city.isBlank())
                ? null
                : RecommendationScoringService.normalizeToken(city);

        ZonedDateTime now = currentDateTime();
        LocalDate today = now.toLocalDate();

        UserProfile profile = normalizedUserId != null
                ? buildUserProfile(normalizedUserId)
                : UserProfile.empty();

        Set<UUID> registeredEventIds = new HashSet<>();
        if (normalizedUserId != null) {
            for (Registration reg : registrationRepository.findConfirmedByUserIdWithEventAndModels(normalizedUserId)) {
                registeredEventIds.add(reg.getEvent().getId());
            }
        }

        List<Event> candidates = loadCandidateEvents(today);
        if (candidates.isEmpty()) {
            return List.of();
        }

        Map<UUID, EventSignals> signalsMap = loadEventSignals(candidates, now.toInstant());
        long maxFavorites = signalsMap.values().stream()
                .mapToLong(EventSignals::favoriteCount)
                .max()
                .orElse(0L);

        List<RecommendationResponse> scoredResults = new ArrayList<>();
        for (Event event : candidates) {
            if (!isEligibleCandidate(event, signalsMap.get(event.getId()), now, registeredEventIds)) {
                continue;
            }
            if (category != null && event.getCategory() != category) {
                continue;
            }
            if (normalizedCityFilter != null
                    && !RecommendationScoringService.normalizeToken(event.getCity()).equals(normalizedCityFilter)) {
                continue;
            }
            if (startDate != null && event.getDate().isBefore(startDate)) {
                continue;
            }
            if (endDate != null && event.getDate().isAfter(endDate)) {
                continue;
            }

            EventSignals signals = signalsMap.get(event.getId());
            ScoredEvent scored = profile.personalized()
                    ? scoringService.scorePersonalized(event, profile, signals, maxFavorites, today)
                    : scoringService.scoreColdStart(event, signals, maxFavorites, today);

            scoredResults.add(toRecommendationResponse(event, signals, scored, now));
        }

        return sortAndLimit(scoredResults, validatedLimit);
    }

    @Override
    @Transactional(readOnly = true)
    public List<RecommendationResponse> getSimilarEvents(UUID eventId, int limit) {
        int validatedLimit = validateLimit(limit);
        Event reference = eventRepository.findByIdWithFeaturedModels(eventId)
                .orElseThrow(() -> new ResourceNotFoundException("EVENT_NOT_FOUND", "Event not found with id: " + eventId));

        ZonedDateTime now = currentDateTime();
        LocalDate today = now.toLocalDate();

        List<Event> candidates = loadCandidateEvents(today);
        if (candidates.isEmpty()) {
            return List.of();
        }

        Map<UUID, EventSignals> signalsMap = loadEventSignals(candidates, now.toInstant());
        List<RecommendationResponse> results = new ArrayList<>();
        for (Event candidate : candidates) {
            if (candidate.getId().equals(eventId)) {
                continue;
            }
            EventSignals signals = signalsMap.get(candidate.getId());
            if (!isEligibleCandidate(candidate, signals, now, Set.of())) {
                continue;
            }
            ScoredEvent scored = scoringService.scoreSimilarity(reference, candidate, signals, today);
            results.add(toRecommendationResponse(candidate, signals, scored, now));
        }

        return sortAndLimit(results, validatedLimit);
    }

    @Override
    @Transactional(readOnly = true)
    public UserPreferenceResponse getUserPreferences(String userId) {
        if (userId == null || userId.isBlank()) {
            throw new BusinessException("INVALID_USER_ID", "User identifier is required.");
        }
        String normalizedUserId = normalizeOptionalUserId(userId);
        UserProfile profile = buildUserProfile(normalizedUserId);

        Map<EventCategory, Double> sortedCategories = new EnumMap<>(EventCategory.class);
        profile.categoryScores().forEach((k, v) -> sortedCategories.put(k, Math.round(v * 1000.0) / 1000.0));

        List<String> preferredModels = profile.modelScores().entrySet().stream()
                .filter(e -> e.getValue() > 0.0)
                .sorted(Map.Entry.<String, Double>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                .map(Map.Entry::getKey)
                .toList();

        List<String> preferredCities = profile.cityScores().entrySet().stream()
                .filter(e -> e.getValue() > 0.0)
                .sorted(Map.Entry.<String, Double>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                .map(Map.Entry::getKey)
                .toList();

        List<EventCategory> disliked = profile.dislikedCategories().stream()
                .sorted(Comparator.comparing(Enum::name))
                .toList();

        return UserPreferenceResponse.builder()
                .personalized(profile.personalized())
                .favoriteCount(profile.favoriteCount())
                .confirmedRegistrationCount(profile.confirmedRegistrationCount())
                .attendedEventCount(profile.attendedEventCount())
                .publishedFeedbackCount(profile.publishedFeedbackCount())
                .categoryAffinities(sortedCategories)
                .preferredModels(preferredModels)
                .preferredCities(preferredCities)
                .dislikedCategories(disliked)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public List<RecommendationResponse> getTrendingEvents(int limit) {
        int validatedLimit = validateLimit(limit);
        ZonedDateTime now = currentDateTime();
        LocalDate today = now.toLocalDate();

        List<Event> candidates = loadCandidateEvents(today);
        if (candidates.isEmpty()) {
            return List.of();
        }

        Map<UUID, EventSignals> signalsMap = loadEventSignals(candidates, now.toInstant());
        long maxRaw = signalsMap.values().stream()
                .mapToLong(s -> s.recentFavorites() * 2L + s.recentRegistrations() * 3L)
                .max()
                .orElse(0L);

        List<RecommendationResponse> results = new ArrayList<>();
        for (Event candidate : candidates) {
            EventSignals signals = signalsMap.get(candidate.getId());
            if (!isEligibleCandidate(candidate, signals, now, Set.of())) {
                continue;
            }
            ScoredEvent scored = scoringService.scoreTrending(candidate, signals, maxRaw, today);
            results.add(toRecommendationResponse(candidate, signals, scored, now));
        }

        return sortAndLimit(results, validatedLimit);
    }

    private UserProfile buildUserProfile(String userId) {
        List<Favorite> favorites = favoriteRepository.findAllByUserIdWithEventAndModels(userId);
        List<Registration> confirmedRegistrations = registrationRepository.findConfirmedByUserIdWithEventAndModels(userId);
        List<EventFeedback> publishedFeedback = eventFeedbackRepository.findPublishedByUserIdWithEventAndModels(userId);

        if (favorites.isEmpty() && confirmedRegistrations.isEmpty() && publishedFeedback.isEmpty()) {
            return UserProfile.empty();
        }

        Map<EventCategory, Double> rawCategories = new EnumMap<>(EventCategory.class);
        Map<String, Double> rawModels = new HashMap<>();
        Map<String, Double> rawCities = new HashMap<>();
        Set<EventCategory> favoriteCategories = new HashSet<>();
        Set<EventCategory> attendedCategories = new HashSet<>();
        Set<String> positiveModels = new HashSet<>();
        Set<String> preferredCities = new HashSet<>();
        Set<EventCategory> dislikedCategories = new HashSet<>();

        for (Favorite fav : favorites) {
            Event e = fav.getEvent();
            favoriteCategories.add(e.getCategory());
            rawCategories.merge(e.getCategory(), 2.0, Double::sum);
            addCitySignal(rawCities, preferredCities, e.getCity(), 1.5);
            addModelSignals(rawModels, positiveModels, e.getFeaturedModels(), 2.0, true);
        }

        long attendedCount = 0;
        for (Registration reg : confirmedRegistrations) {
            Event e = reg.getEvent();
            boolean checkedIn = reg.getTicket() != null && Boolean.TRUE.equals(reg.getTicket().getUsed());
            if (checkedIn) {
                attendedCount++;
                attendedCategories.add(e.getCategory());
                rawCategories.merge(e.getCategory(), 3.0, Double::sum);
                addCitySignal(rawCities, preferredCities, e.getCity(), 2.5);
                addModelSignals(rawModels, positiveModels, e.getFeaturedModels(), 2.5, true);
            } else {
                // Simple registration carries lower weight than verified attendance or positive feedback.
                rawCategories.merge(e.getCategory(), 1.0, Double::sum);
                addCitySignal(rawCities, preferredCities, e.getCity(), 1.0);
                addModelSignals(rawModels, positiveModels, e.getFeaturedModels(), 0.75, false);
            }
        }

        for (EventFeedback fb : publishedFeedback) {
            Event e = fb.getRegistration().getEvent();
            int overall = fb.getOverallRating();
            if (overall >= 4 || fb.getSentiment() == SentimentType.POSITIVE) {
                double boost = overall == 5 ? 3.5 : 2.5;
                rawCategories.merge(e.getCategory(), boost, Double::sum);
                addCitySignal(rawCities, preferredCities, e.getCity(), 2.0);
                addModelSignals(rawModels, positiveModels, e.getFeaturedModels(), boost, true);
            } else if (overall <= 2 || fb.getSentiment() == SentimentType.NEGATIVE) {
                double penalty = overall == 1 ? -3.0 : -2.0;
                rawCategories.merge(e.getCategory(), penalty, Double::sum);
                dislikedCategories.add(e.getCategory());
                addModelSignals(rawModels, positiveModels, e.getFeaturedModels(), penalty * 0.75, false);
            }
        }

        Map<EventCategory, Double> normalizedCategories = normalizeCategoryScores(rawCategories);
        Map<String, Double> normalizedModels = normalizeStringScores(rawModels);
        Map<String, Double> normalizedCities = normalizeStringScores(rawCities);

        return new UserProfile(
                true,
                favorites.size(),
                confirmedRegistrations.size(),
                attendedCount,
                publishedFeedback.size(),
                normalizedCategories,
                normalizedModels,
                normalizedCities,
                favoriteCategories,
                attendedCategories,
                positiveModels,
                preferredCities,
                dislikedCategories
        );
    }

    private void addCitySignal(
            Map<String, Double> rawCities,
            Set<String> preferredCities,
            String city,
            double weight
    ) {
        String token = RecommendationScoringService.normalizeToken(city);
        if (!token.isEmpty()) {
            rawCities.merge(token, weight, Double::sum);
            if (weight > 0) {
                preferredCities.add(token);
            }
        }
    }

    private void addModelSignals(
            Map<String, Double> rawModels,
            Set<String> positiveModels,
            List<String> models,
            double weight,
            boolean markPreferred
    ) {
        if (models == null) {
            return;
        }
        for (String model : models) {
            String token = RecommendationScoringService.normalizeToken(model);
            if (!token.isEmpty()) {
                rawModels.merge(token, weight, Double::sum);
                if (markPreferred && weight > 0) {
                    positiveModels.add(token);
                }
            }
        }
    }

    private Map<EventCategory, Double> normalizeCategoryScores(Map<EventCategory, Double> raw) {
        double max = raw.values().stream().mapToDouble(Double::doubleValue).max().orElse(0.0);
        Map<EventCategory, Double> normalized = new EnumMap<>(EventCategory.class);
        if (max <= 0.0) {
            return normalized;
        }
        raw.forEach((k, v) -> {
            if (v > 0.0) {
                normalized.put(k, Math.min(1.0, v / max));
            }
        });
        return normalized;
    }

    private Map<String, Double> normalizeStringScores(Map<String, Double> raw) {
        double max = raw.values().stream().mapToDouble(Double::doubleValue).max().orElse(0.0);
        Map<String, Double> normalized = new LinkedHashMap<>();
        if (max <= 0.0) {
            return normalized;
        }
        raw.forEach((k, v) -> {
            if (v > 0.0) {
                normalized.put(k, Math.min(1.0, v / max));
            }
        });
        return normalized;
    }

    private List<Event> loadCandidateEvents(LocalDate today) {
        List<UUID> candidateIds = eventRepository.findCandidateIds(
                today,
                CANDIDATE_STATUSES,
                PageRequest.of(0, properties.getMaxCandidates())
        );
        if (candidateIds.isEmpty()) {
            return List.of();
        }
        return eventRepository.findAllByIdInWithFeaturedModels(candidateIds);
    }

    private Map<UUID, EventSignals> loadEventSignals(List<Event> candidates, Instant nowInstant) {
        List<UUID> ids = candidates.stream().map(Event::getId).toList();
        Instant recentSince = nowInstant.minus(properties.getTrendingWindowDays(), ChronoUnit.DAYS);

        Map<UUID, Long> confirmedCounts = toCountMap(registrationRepository.countConfirmedByEventIds(ids));
        Map<UUID, Long> activeOfferCounts = toCountMap(waitingListRepository.countActiveOffersByEventIds(ids, nowInstant));
        Map<UUID, Long> favoriteCounts = toCountMap(favoriteRepository.countByEventIds(ids));
        Map<UUID, Long> recentRegCounts = toCountMap(registrationRepository.countRecentConfirmedByEventIds(ids, recentSince));
        Map<UUID, Long> recentFavCounts = toCountMap(favoriteRepository.countRecentByEventIds(ids, recentSince));

        Map<UUID, EventSignals> result = new HashMap<>(ids.size());
        for (UUID id : ids) {
            result.put(id, new EventSignals(
                    confirmedCounts.getOrDefault(id, 0L),
                    activeOfferCounts.getOrDefault(id, 0L),
                    favoriteCounts.getOrDefault(id, 0L),
                    recentRegCounts.getOrDefault(id, 0L),
                    recentFavCounts.getOrDefault(id, 0L)
            ));
        }
        return result;
    }

    private Map<UUID, Long> toCountMap(List<Object[]> rows) {
        Map<UUID, Long> map = new HashMap<>();
        for (Object[] row : rows) {
            map.put((UUID) row[0], ((Number) row[1]).longValue());
        }
        return map;
    }

    private boolean isEligibleCandidate(
            Event event,
            EventSignals signals,
            ZonedDateTime now,
            Set<UUID> registeredEventIds
    ) {
        if (event.getStatus() == EventStatus.CANCELLED
                || event.getStatus() == EventStatus.POSTPONED
                || event.getStatus() == EventStatus.COMPLETED
                || event.getStatus() == EventStatus.FULL) {
            return false;
        }
        if (registeredEventIds.contains(event.getId())) {
            return false;
        }
        if (hasEventStarted(event, now)) {
            return false;
        }
        long availableSpots = event.getCapacity() - signals.confirmedCount() - signals.activeOffers();
        return availableSpots > 0;
    }

    private RecommendationResponse toRecommendationResponse(
            Event event,
            EventSignals signals,
            ScoredEvent scored,
            ZonedDateTime now
    ) {
        EventResponse eventResponse = eventMapper.toResponse(event, signals.confirmedCount(), List.of());
        eventResponse.setStatus(resolveEffectiveStatus(event, signals.confirmedCount(), signals.activeOffers(), now));
        return RecommendationResponse.builder()
                .event(eventResponse)
                .score(scored.score())
                .personalized(scored.personalized())
                .reasons(scored.reasons())
                .scoreBreakdown(scored.breakdown())
                .build();
    }

    private List<RecommendationResponse> sortAndLimit(List<RecommendationResponse> list, int limit) {
        return list.stream()
                .sorted(Comparator
                        .comparingDouble(RecommendationResponse::getScore).reversed()
                        .thenComparing(r -> r.getEvent().getDate())
                        .thenComparing(r -> r.getEvent().getId()))
                .limit(limit)
                .toList();
    }

    private EventStatus resolveEffectiveStatus(
            Event event,
            long confirmedCount,
            long activeOffers,
            ZonedDateTime now
    ) {
        if (event.getStatus() == EventStatus.CANCELLED || event.getStatus() == EventStatus.POSTPONED) {
            return event.getStatus();
        }
        if (event.getStatus() == EventStatus.COMPLETED || hasEventEnded(event, now)) {
            return EventStatus.COMPLETED;
        }
        if (confirmedCount + activeOffers >= event.getCapacity()) {
            return EventStatus.FULL;
        }
        return event.getStatus();
    }

    private boolean hasEventStarted(Event event, ZonedDateTime now) {
        ParsedTimeRange range = parseTimeRange(event.getTimeRange());
        LocalDate today = now.toLocalDate();
        if (event.getDate().isBefore(today)) {
            return true;
        }
        if (event.getDate().isEqual(today)) {
            return !now.toLocalTime().isBefore(range.startTime());
        }
        return false;
    }

    private boolean hasEventEnded(Event event, ZonedDateTime now) {
        ParsedTimeRange range = parseTimeRange(event.getTimeRange());
        LocalDate today = now.toLocalDate();
        if (event.getDate().isBefore(today)) {
            return true;
        }
        if (event.getDate().isEqual(today)) {
            return !now.toLocalTime().isBefore(range.endTime());
        }
        return false;
    }

    private ParsedTimeRange parseTimeRange(String raw) {
        Matcher matcher = TIME_RANGE_PATTERN.matcher(raw.trim());
        if (!matcher.matches()) {
            throw new BusinessException("INVALID_TIME_RANGE", "Invalid event time range: " + raw);
        }
        LocalTime start = LocalTime.of(Integer.parseInt(matcher.group(1)), Integer.parseInt(matcher.group(2)));
        LocalTime end = LocalTime.of(Integer.parseInt(matcher.group(3)), Integer.parseInt(matcher.group(4)));
        return new ParsedTimeRange(start, end);
    }

    private int validateLimit(int limit) {
        if (limit < 1 || limit > MAX_LIMIT) {
            throw new BusinessException("INVALID_LIMIT", "Limit must be between 1 and " + MAX_LIMIT + ".");
        }
        return limit;
    }

    private void validateDateRange(LocalDate startDate, LocalDate endDate) {
        if (startDate != null && endDate != null && startDate.isAfter(endDate)) {
            throw new BusinessException("INVALID_DATE_RANGE", "startDate must be on or before endDate.");
        }
    }

    private String normalizeOptionalUserId(String userId) {
        if (userId == null || userId.isBlank()) {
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

    private ZonedDateTime currentDateTime() {
        ZoneId zoneId = ZoneId.of(timezone);
        return clock != null ? ZonedDateTime.now(clock).withZoneSameInstant(zoneId) : ZonedDateTime.now(zoneId);
    }

    void setClock(Clock clock) {
        this.clock = clock;
    }

    private record ParsedTimeRange(LocalTime startTime, LocalTime endTime) {
    }
}
