package tn.esprit.eventservice.service;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.eventservice.dto.AnalyticsOverviewResponse;
import tn.esprit.eventservice.dto.AnalyticsTimeseriesPoint;
import tn.esprit.eventservice.dto.CategoryAnalyticsResponse;
import tn.esprit.eventservice.dto.CityAnalyticsResponse;
import tn.esprit.eventservice.dto.EventAnalyticsResponse;
import tn.esprit.eventservice.dto.EventRankingItem;
import tn.esprit.eventservice.dto.FeedbackAnalyticsResponse;
import tn.esprit.eventservice.dto.SessionAnalyticsResponse;
import tn.esprit.eventservice.dto.SessionAnalyticsResponse.SessionPopularityItem;
import tn.esprit.eventservice.dto.WaitingListAnalyticsResponse;
import tn.esprit.eventservice.entity.Event;
import tn.esprit.eventservice.entity.EventSession;
import tn.esprit.eventservice.entity.WaitingListEntry;
import tn.esprit.eventservice.enums.AnalyticsGranularity;
import tn.esprit.eventservice.enums.AnalyticsRankingMetric;
import tn.esprit.eventservice.enums.EventCategory;
import tn.esprit.eventservice.enums.EventStatus;
import tn.esprit.eventservice.enums.FeedbackStatus;
import tn.esprit.eventservice.enums.RegistrationStatus;
import tn.esprit.eventservice.enums.SentimentType;
import tn.esprit.eventservice.enums.SessionBookingStatus;
import tn.esprit.eventservice.enums.SessionStatus;
import tn.esprit.eventservice.enums.WaitingListStatus;
import tn.esprit.eventservice.exception.BusinessException;
import tn.esprit.eventservice.exception.ResourceNotFoundException;
import tn.esprit.eventservice.repository.EventFeedbackRepository;
import tn.esprit.eventservice.repository.EventRepository;
import tn.esprit.eventservice.repository.EventSessionRepository;
import tn.esprit.eventservice.repository.EventSpecifications;
import tn.esprit.eventservice.repository.FavoriteRepository;
import tn.esprit.eventservice.repository.RegistrationRepository;
import tn.esprit.eventservice.repository.SessionBookingRepository;
import tn.esprit.eventservice.repository.TicketRepository;
import tn.esprit.eventservice.repository.WaitingListRepository;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.WeekFields;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class AnalyticsServiceImpl implements IAnalyticsService {

    private static final int MAX_LIMIT = 50;
    private static final Pattern TIME_RANGE_PATTERN =
            Pattern.compile("^([01]\\d|2[0-3]):([0-5]\\d)\\s*[–-]\\s*([01]\\d|2[0-3]):([0-5]\\d)$");
    private static final Sort DEFAULT_SORT =
            Sort.by(Sort.Direction.ASC, "date").and(Sort.by(Sort.Direction.ASC, "id"));

    private final EventRepository eventRepository;
    private final RegistrationRepository registrationRepository;
    private final TicketRepository ticketRepository;
    private final FavoriteRepository favoriteRepository;
    private final WaitingListRepository waitingListRepository;
    private final EventSessionRepository eventSessionRepository;
    private final SessionBookingRepository sessionBookingRepository;
    private final EventFeedbackRepository eventFeedbackRepository;

    @Value("${event.timezone:Africa/Tunis}")
    private String timezone = "Africa/Tunis";

    private Clock clock;

    @Override
    @Transactional(readOnly = true)
    public AnalyticsOverviewResponse getOverview(
            LocalDate startDate,
            LocalDate endDate,
            EventCategory category,
            EventStatus status,
            String city
    ) {
        AnalyticsDataset dataset = loadDataset(startDate, endDate, category, status, city);

        Map<EventStatus, Long> byStatus = new EnumMap<>(EventStatus.class);
        for (EventStatus st : EventStatus.values()) {
            byStatus.put(st, 0L);
        }

        long operationalCapacity = 0L;
        long operationalConfirmed = 0L;
        long totalConfirmed = 0L;
        long completedEventsCount = 0L;
        long completedConfirmed = 0L;
        long checkedInCount = 0L;
        long totalFavorites = 0L;
        long publishedFeedbackCount = 0L;
        double overallRatingSum = 0.0;

        for (EventRow row : dataset.rows()) {
            byStatus.merge(row.effectiveStatus(), 1L, Long::sum);
            totalConfirmed += row.confirmedRegistrations();
            totalFavorites += row.favoritesCount();
            publishedFeedbackCount += row.publishedFeedbackCount();
            overallRatingSum += row.overallRatingSum();

            if (row.effectiveStatus() != EventStatus.CANCELLED && row.effectiveStatus() != EventStatus.POSTPONED) {
                operationalCapacity += row.event().getCapacity();
                operationalConfirmed += row.confirmedRegistrations();
            }
            if (row.effectiveStatus() == EventStatus.COMPLETED) {
                completedEventsCount++;
                completedConfirmed += row.confirmedRegistrations();
                checkedInCount += row.checkedInCount();
            }
        }

        long noShowCount = Math.max(0L, completedConfirmed - checkedInCount);
        long totalSessions = dataset.sessions().size();
        long totalSessionBookings = dataset.sessionBookedCounts().values().stream().mapToLong(Long::longValue).sum();

        return AnalyticsOverviewResponse.builder()
                .totalEvents(dataset.rows().size())
                .eventsByStatus(byStatus)
                .operationalCapacity(operationalCapacity)
                .totalConfirmedRegistrations(totalConfirmed)
                .overallFillRate(percentage(operationalConfirmed, operationalCapacity))
                .completedEventsCount(completedEventsCount)
                .completedConfirmedRegistrations(completedConfirmed)
                .checkedInCount(checkedInCount)
                .noShowCount(noShowCount)
                .attendanceRate(percentage(checkedInCount, completedConfirmed))
                .noShowRate(percentage(noShowCount, completedConfirmed))
                .totalFavorites(totalFavorites)
                .totalSessions(totalSessions)
                .totalSessionBookings(totalSessionBookings)
                .publishedFeedbackCount(publishedFeedbackCount)
                .averageOverallRating(average(overallRatingSum, publishedFeedbackCount))
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public EventAnalyticsResponse getEventAnalytics(UUID eventId) {
        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> new ResourceNotFoundException("EVENT_NOT_FOUND", "Event not found with id: " + eventId));

        AnalyticsDataset dataset = buildDatasetForEvents(List.of(event), currentDateTime());
        EventRow row = dataset.rows().get(0);
        boolean completed = row.effectiveStatus() == EventStatus.COMPLETED;
        long checkedIn = completed ? row.checkedInCount() : 0L;
        long noShow = completed ? Math.max(0L, row.confirmedRegistrations() - checkedIn) : 0L;

        long sessionCount = dataset.sessions().size();
        long sessionBookingsCount = dataset.sessions().stream()
                .mapToLong(s -> dataset.sessionBookedCounts().getOrDefault(s.getId(), 0L))
                .sum();

        return EventAnalyticsResponse.builder()
                .eventId(event.getId())
                .title(event.getTitle())
                .category(event.getCategory())
                .city(event.getCity())
                .date(event.getDate())
                .effectiveStatus(row.effectiveStatus())
                .capacity(event.getCapacity())
                .confirmedRegistrations(row.confirmedRegistrations())
                .cancelledRegistrations(row.cancelledRegistrations())
                .fillRate(percentage(row.confirmedRegistrations(), event.getCapacity()))
                .completed(completed)
                .checkedInCount(checkedIn)
                .noShowCount(noShow)
                .attendanceRate(completed ? percentage(checkedIn, row.confirmedRegistrations()) : 0.0)
                .noShowRate(completed ? percentage(noShow, row.confirmedRegistrations()) : 0.0)
                .favoritesCount(row.favoritesCount())
                .waitingCount(row.waitingCount())
                .offeredCount(row.offeredCount())
                .convertedWaitingCount(row.convertedWaitingCount())
                .expiredWaitingCount(row.expiredWaitingCount())
                .sessionCount(sessionCount)
                .sessionBookingsCount(sessionBookingsCount)
                .publishedFeedbackCount(row.publishedFeedbackCount())
                .averageOverallRating(average(row.overallRatingSum(), row.publishedFeedbackCount()))
                .sentimentCounts(row.sentimentCounts())
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public List<AnalyticsTimeseriesPoint> getTimeseries(
            LocalDate startDate,
            LocalDate endDate,
            EventCategory category,
            EventStatus status,
            String city,
            AnalyticsGranularity granularity
    ) {
        AnalyticsGranularity effGranularity = granularity != null ? granularity : AnalyticsGranularity.MONTH;
        AnalyticsDataset dataset = loadDataset(startDate, endDate, category, status, city);

        Map<String, List<EventRow>> grouped = new TreeMap<>();
        for (EventRow row : dataset.rows()) {
            String key = formatPeriodKey(row.event().getDate(), effGranularity);
            grouped.computeIfAbsent(key, k -> new ArrayList<>()).add(row);
        }

        List<AnalyticsTimeseriesPoint> points = new ArrayList<>(grouped.size());
        for (Map.Entry<String, List<EventRow>> entry : grouped.entrySet()) {
            long eventsCount = entry.getValue().size();
            long confirmed = 0L;
            long checkedIn = 0L;
            long favorites = 0L;
            long feedbackCount = 0L;
            double ratingSum = 0.0;
            for (EventRow r : entry.getValue()) {
                confirmed += r.confirmedRegistrations();
                if (r.effectiveStatus() == EventStatus.COMPLETED) {
                    checkedIn += r.checkedInCount();
                }
                favorites += r.favoritesCount();
                feedbackCount += r.publishedFeedbackCount();
                ratingSum += r.overallRatingSum();
            }
            points.add(AnalyticsTimeseriesPoint.builder()
                    .period(entry.getKey())
                    .eventsCount(eventsCount)
                    .confirmedRegistrations(confirmed)
                    .checkedInCount(checkedIn)
                    .favoritesCount(favorites)
                    .publishedFeedbackCount(feedbackCount)
                    .averageRating(average(ratingSum, feedbackCount))
                    .build());
        }
        return points;
    }

    @Override
    @Transactional(readOnly = true)
    public List<CategoryAnalyticsResponse> getCategoryAnalytics(
            LocalDate startDate,
            LocalDate endDate,
            EventStatus status,
            String city
    ) {
        AnalyticsDataset dataset = loadDataset(startDate, endDate, null, status, city);
        Map<EventCategory, List<EventRow>> grouped = new EnumMap<>(EventCategory.class);
        for (EventRow row : dataset.rows()) {
            grouped.computeIfAbsent(row.event().getCategory(), k -> new ArrayList<>()).add(row);
        }

        return grouped.entrySet().stream()
                .map(entry -> {
                    AggregateBucket bucket = aggregateRows(entry.getValue());
                    return CategoryAnalyticsResponse.builder()
                            .category(entry.getKey())
                            .eventsCount(entry.getValue().size())
                            .operationalCapacity(bucket.operationalCapacity())
                            .confirmedRegistrations(bucket.totalConfirmed())
                            .fillRate(percentage(bucket.operationalConfirmed(), bucket.operationalCapacity()))
                            .checkedInCount(bucket.checkedInCount())
                            .attendanceRate(percentage(bucket.checkedInCount(), bucket.completedConfirmed()))
                            .favoritesCount(bucket.favoritesCount())
                            .publishedFeedbackCount(bucket.feedbackCount())
                            .averageRating(average(bucket.ratingSum(), bucket.feedbackCount()))
                            .build();
                })
                .sorted(Comparator.comparingLong(CategoryAnalyticsResponse::getEventsCount).reversed()
                        .thenComparing(c -> c.getCategory().name()))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<CityAnalyticsResponse> getCityAnalytics(
            LocalDate startDate,
            LocalDate endDate,
            EventCategory category,
            EventStatus status
    ) {
        AnalyticsDataset dataset = loadDataset(startDate, endDate, category, status, null);
        Map<String, List<EventRow>> grouped = new LinkedHashMap<>();
        Map<String, String> displayCity = new HashMap<>();

        for (EventRow row : dataset.rows()) {
            String key = normalizeText(row.event().getCity());
            displayCity.putIfAbsent(key, row.event().getCity().trim());
            grouped.computeIfAbsent(key, k -> new ArrayList<>()).add(row);
        }

        return grouped.entrySet().stream()
                .map(entry -> {
                    AggregateBucket bucket = aggregateRows(entry.getValue());
                    return CityAnalyticsResponse.builder()
                            .city(displayCity.get(entry.getKey()))
                            .eventsCount(entry.getValue().size())
                            .operationalCapacity(bucket.operationalCapacity())
                            .confirmedRegistrations(bucket.totalConfirmed())
                            .fillRate(percentage(bucket.operationalConfirmed(), bucket.operationalCapacity()))
                            .checkedInCount(bucket.checkedInCount())
                            .attendanceRate(percentage(bucket.checkedInCount(), bucket.completedConfirmed()))
                            .favoritesCount(bucket.favoritesCount())
                            .publishedFeedbackCount(bucket.feedbackCount())
                            .averageRating(average(bucket.ratingSum(), bucket.feedbackCount()))
                            .build();
                })
                .sorted(Comparator.comparingLong(CityAnalyticsResponse::getEventsCount).reversed()
                        .thenComparing(CityAnalyticsResponse::getCity))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public WaitingListAnalyticsResponse getWaitingListAnalytics(
            LocalDate startDate,
            LocalDate endDate,
            EventCategory category,
            EventStatus status,
            String city
    ) {
        AnalyticsDataset dataset = loadDataset(startDate, endDate, category, status, city);
        long waiting = 0L;
        long offered = 0L;
        long confirmed = 0L;
        long expired = 0L;
        long cancelled = 0L;

        for (EventRow row : dataset.rows()) {
            waiting += row.waitingCount();
            offered += row.offeredCount();
            confirmed += row.convertedWaitingCount();
            expired += row.expiredWaitingCount();
            cancelled += row.cancelledWaitingCount();
        }
        long total = waiting + offered + confirmed + expired + cancelled;
        long decidedOffers = offered + confirmed + expired;

        Double avgWaitMinutes = null;
        if (!dataset.eventIds().isEmpty()) {
            List<WaitingListEntry> offeredEntries = waitingListRepository
                    .findByEventIdInAndOfferedAtIsNotNull(dataset.eventIds());
            if (!offeredEntries.isEmpty()) {
                double totalMinutes = 0.0;
                int count = 0;
                for (WaitingListEntry entry : offeredEntries) {
                    if (entry.getJoinedAt() != null && entry.getOfferedAt() != null
                            && !entry.getOfferedAt().isBefore(entry.getJoinedAt())) {
                        totalMinutes += Duration.between(entry.getJoinedAt(), entry.getOfferedAt()).toSeconds() / 60.0;
                        count++;
                    }
                }
                if (count > 0) {
                    avgWaitMinutes = round2(totalMinutes / count);
                }
            }
        }

        return WaitingListAnalyticsResponse.builder()
                .totalEntries(total)
                .waitingCount(waiting)
                .offeredCount(offered)
                .confirmedCount(confirmed)
                .expiredCount(expired)
                .cancelledCount(cancelled)
                .conversionRate(percentage(confirmed, decidedOffers))
                .expirationRate(percentage(expired, decidedOffers))
                .averageWaitMinutes(avgWaitMinutes)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public SessionAnalyticsResponse getSessionAnalytics(
            LocalDate startDate,
            LocalDate endDate,
            EventCategory category,
            EventStatus status,
            String city,
            int limit
    ) {
        int validatedLimit = validateLimit(limit);
        AnalyticsDataset dataset = loadDataset(startDate, endDate, category, status, city);

        long scheduled = 0L;
        long cancelled = 0L;
        long completed = 0L;
        long operationalCapacity = 0L;
        long confirmedBookings = 0L;

        List<SessionPopularityItem> items = new ArrayList<>();
        for (EventSession session : dataset.sessions()) {
            SessionStatus effStatus = resolveSessionStatus(session, dataset.now());
            if (effStatus == SessionStatus.CANCELLED) {
                cancelled++;
            } else if (effStatus == SessionStatus.COMPLETED) {
                completed++;
            } else {
                scheduled++;
            }

            long booked = dataset.sessionBookedCounts().getOrDefault(session.getId(), 0L);
            if (effStatus != SessionStatus.CANCELLED) {
                operationalCapacity += session.getCapacity();
                confirmedBookings += booked;
            }
            items.add(SessionPopularityItem.builder()
                    .sessionId(session.getId())
                    .eventId(session.getEvent().getId())
                    .eventTitle(session.getEvent().getTitle())
                    .sessionTitle(session.getTitle())
                    .type(session.getType())
                    .capacity(session.getCapacity())
                    .confirmedBookings(booked)
                    .fillRate(percentage(booked, session.getCapacity()))
                    .build());
        }

        List<SessionPopularityItem> topSessions = items.stream()
                .sorted(Comparator.comparingLong(SessionPopularityItem::getConfirmedBookings).reversed()
                        .thenComparingDouble(SessionPopularityItem::getFillRate).reversed()
                        .thenComparing(SessionPopularityItem::getSessionId))
                .limit(validatedLimit)
                .toList();

        return SessionAnalyticsResponse.builder()
                .totalSessions(dataset.sessions().size())
                .scheduledSessions(scheduled)
                .cancelledSessions(cancelled)
                .completedSessions(completed)
                .totalSessionCapacity(operationalCapacity)
                .confirmedBookings(confirmedBookings)
                .overallFillRate(percentage(confirmedBookings, operationalCapacity))
                .topSessions(topSessions)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public FeedbackAnalyticsResponse getFeedbackAnalytics(
            LocalDate startDate,
            LocalDate endDate,
            EventCategory category,
            EventStatus status,
            String city
    ) {
        AnalyticsDataset dataset = loadDataset(startDate, endDate, category, status, city);

        long published = 0L;
        long hidden = 0L;
        long deleted = 0L;
        double overallSum = 0.0;
        double orgSum = 0.0;
        double actSum = 0.0;
        double venueSum = 0.0;
        double staffSum = 0.0;
        long checkedInTotal = 0L;

        Map<SentimentType, Long> sentimentCounts = new EnumMap<>(SentimentType.class);
        for (SentimentType type : SentimentType.values()) {
            sentimentCounts.put(type, 0L);
        }

        for (EventRow row : dataset.rows()) {
            published += row.publishedFeedbackCount();
            hidden += row.hiddenFeedbackCount();
            deleted += row.deletedFeedbackCount();
            overallSum += row.overallRatingSum();
            orgSum += row.organizationRatingSum();
            actSum += row.activitiesRatingSum();
            venueSum += row.venueRatingSum();
            staffSum += row.staffRatingSum();
            if (row.effectiveStatus() == EventStatus.COMPLETED) {
                checkedInTotal += row.checkedInCount();
            }
            row.sentimentCounts().forEach((k, v) -> sentimentCounts.merge(k, v, Long::sum));
        }

        Map<Integer, Long> ratingDistribution = new LinkedHashMap<>();
        for (int star = 1; star <= 5; star++) {
            ratingDistribution.put(star, 0L);
        }
        if (!dataset.eventIds().isEmpty()) {
            for (Object[] row : eventFeedbackRepository.countPublishedRatingDistributionByEventIds(dataset.eventIds())) {
                ratingDistribution.put(((Number) row[0]).intValue(), ((Number) row[1]).longValue());
            }
        }

        Map<SentimentType, Double> sentimentPercentages = new EnumMap<>(SentimentType.class);
        for (SentimentType type : SentimentType.values()) {
            sentimentPercentages.put(type, percentage(sentimentCounts.get(type), published));
        }

        return FeedbackAnalyticsResponse.builder()
                .publishedCount(published)
                .hiddenCount(hidden)
                .deletedCount(deleted)
                .averageOverallRating(average(overallSum, published))
                .averageOrganizationRating(average(orgSum, published))
                .averageActivitiesRating(average(actSum, published))
                .averageVenueRating(average(venueSum, published))
                .averageStaffRating(average(staffSum, published))
                .ratingDistribution(ratingDistribution)
                .sentimentCounts(sentimentCounts)
                .sentimentPercentages(sentimentPercentages)
                .responseRate(percentage(published, checkedInTotal))
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public List<EventRankingItem> getRankings(
            LocalDate startDate,
            LocalDate endDate,
            EventCategory category,
            EventStatus status,
            String city,
            AnalyticsRankingMetric metric,
            int limit
    ) {
        int validatedLimit = validateLimit(limit);
        AnalyticsRankingMetric effMetric = metric != null ? metric : AnalyticsRankingMetric.POPULARITY;
        AnalyticsDataset dataset = loadDataset(startDate, endDate, category, status, city);

        List<EventRankingItem> items = new ArrayList<>();
        for (EventRow row : dataset.rows()) {
            if (effMetric == AnalyticsRankingMetric.ATTENDANCE && row.effectiveStatus() != EventStatus.COMPLETED) {
                continue;
            }
            if (effMetric == AnalyticsRankingMetric.SATISFACTION && row.publishedFeedbackCount() == 0) {
                continue;
            }

            double fillRate = percentage(row.confirmedRegistrations(), row.event().getCapacity());
            double attendanceRate = row.effectiveStatus() == EventStatus.COMPLETED
                    ? percentage(row.checkedInCount(), row.confirmedRegistrations())
                    : 0.0;
            double avgRating = average(row.overallRatingSum(), row.publishedFeedbackCount());

            double metricValue = switch (effMetric) {
                case POPULARITY -> row.confirmedRegistrations() + row.favoritesCount();
                case FILL_RATE -> fillRate;
                case ATTENDANCE -> attendanceRate;
                case SATISFACTION -> avgRating;
            };

            items.add(EventRankingItem.builder()
                    .eventId(row.event().getId())
                    .title(row.event().getTitle())
                    .category(row.event().getCategory())
                    .city(row.event().getCity())
                    .date(row.event().getDate())
                    .effectiveStatus(row.effectiveStatus())
                    .metricValue(round2(metricValue))
                    .confirmedRegistrations(row.confirmedRegistrations())
                    .capacity(row.event().getCapacity())
                    .fillRate(fillRate)
                    .favoritesCount(row.favoritesCount())
                    .checkedInCount(row.effectiveStatus() == EventStatus.COMPLETED ? row.checkedInCount() : 0L)
                    .attendanceRate(attendanceRate)
                    .averageRating(avgRating)
                    .build());
        }

        return items.stream()
                .sorted(Comparator.comparingDouble(EventRankingItem::getMetricValue).reversed()
                        .thenComparing(EventRankingItem::getDate)
                        .thenComparing(EventRankingItem::getEventId))
                .limit(validatedLimit)
                .toList();
    }

    AnalyticsDataset loadDataset(
            LocalDate startDate,
            LocalDate endDate,
            EventCategory category,
            EventStatus status,
            String city
    ) {
        if (startDate != null && endDate != null && startDate.isAfter(endDate)) {
            throw new BusinessException("INVALID_DATE_RANGE", "startDate must be on or before endDate.");
        }

        List<Event> candidates = eventRepository.findAll(
                EventSpecifications.withFilters(category, null, null, null),
                DEFAULT_SORT
        );

        String normalizedCity = (city == null || city.isBlank()) ? null : normalizeText(city);
        List<Event> preFiltered = candidates.stream()
                .filter(e -> startDate == null || !e.getDate().isBefore(startDate))
                .filter(e -> endDate == null || !e.getDate().isAfter(endDate))
                .filter(e -> normalizedCity == null || normalizeText(e.getCity()).equals(normalizedCity))
                .toList();

        ZonedDateTime now = currentDateTime();
        AnalyticsDataset full = buildDatasetForEvents(preFiltered, now);
        if (status == null) {
            return full;
        }

        List<EventRow> statusFilteredRows = full.rows().stream()
                .filter(r -> r.effectiveStatus() == status)
                .toList();
        List<UUID> filteredIds = statusFilteredRows.stream().map(r -> r.event().getId()).toList();
        List<EventSession> filteredSessions = full.sessions().stream()
                .filter(s -> filteredIds.contains(s.getEvent().getId()))
                .toList();

        return new AnalyticsDataset(statusFilteredRows, filteredIds, filteredSessions, full.sessionBookedCounts(), now);
    }

    private AnalyticsDataset buildDatasetForEvents(List<Event> events, ZonedDateTime now) {
        if (events.isEmpty()) {
            return new AnalyticsDataset(List.of(), List.of(), List.of(), Map.of(), now);
        }

        List<UUID> eventIds = events.stream().map(Event::getId).toList();
        Instant nowInstant = now.toInstant();

        Map<UUID, Map<RegistrationStatus, Long>> regCounts = new HashMap<>();
        for (Object[] row : registrationRepository.countByEventIdsGroupedByStatus(eventIds)) {
            regCounts.computeIfAbsent((UUID) row[0], k -> new EnumMap<>(RegistrationStatus.class))
                    .put((RegistrationStatus) row[1], ((Number) row[2]).longValue());
        }

        Map<UUID, Long> activeOffers = new HashMap<>();
        for (Object[] row : waitingListRepository.countActiveOffersByEventIds(eventIds, nowInstant)) {
            activeOffers.put((UUID) row[0], ((Number) row[1]).longValue());
        }

        Map<UUID, Map<WaitingListStatus, Long>> waitingCounts = new HashMap<>();
        for (Object[] row : waitingListRepository.countByEventIdsGroupedByStatus(eventIds)) {
            waitingCounts.computeIfAbsent((UUID) row[0], k -> new EnumMap<>(WaitingListStatus.class))
                    .put((WaitingListStatus) row[1], ((Number) row[2]).longValue());
        }

        Map<UUID, Long> usedTicketCounts = new HashMap<>();
        for (Object[] row : ticketRepository.countUsedByEventIds(eventIds)) {
            usedTicketCounts.put((UUID) row[0], ((Number) row[1]).longValue());
        }

        Map<UUID, Long> favoriteCounts = new HashMap<>();
        for (Object[] row : favoriteRepository.countByEventIds(eventIds)) {
            favoriteCounts.put((UUID) row[0], ((Number) row[1]).longValue());
        }

        Map<UUID, FeedbackAgg> feedbackAggs = new HashMap<>();
        for (Object[] row : eventFeedbackRepository.aggregatePublishedSumsByEventIds(eventIds)) {
            feedbackAggs.put((UUID) row[0], new FeedbackAgg(
                    ((Number) row[1]).longValue(),
                    ((Number) row[2]).doubleValue(),
                    ((Number) row[3]).doubleValue(),
                    ((Number) row[4]).doubleValue(),
                    ((Number) row[5]).doubleValue(),
                    ((Number) row[6]).doubleValue()
            ));
        }

        Map<UUID, Map<FeedbackStatus, Long>> feedbackStatusCounts = new HashMap<>();
        for (Object[] row : eventFeedbackRepository.countByEventIdsGroupedByStatus(eventIds)) {
            feedbackStatusCounts.computeIfAbsent((UUID) row[0], k -> new EnumMap<>(FeedbackStatus.class))
                    .put((FeedbackStatus) row[1], ((Number) row[2]).longValue());
        }

        Map<UUID, Map<SentimentType, Long>> sentimentByEvent = new HashMap<>();
        for (Object[] row : eventFeedbackRepository.countPublishedSentimentsByEventIds(eventIds)) {
            sentimentByEvent.computeIfAbsent((UUID) row[0], k -> new EnumMap<>(SentimentType.class))
                    .put((SentimentType) row[1], ((Number) row[2]).longValue());
        }

        List<EventSession> sessions = eventSessionRepository.findByEventIdInWithEvent(eventIds);
        Map<UUID, Long> sessionBookedCounts = new HashMap<>();
        if (!sessions.isEmpty()) {
            List<UUID> sessionIds = sessions.stream().map(EventSession::getId).toList();
            for (Object[] row : sessionBookingRepository.countBySessionIdsAndStatus(
                    sessionIds, SessionBookingStatus.CONFIRMED)) {
                sessionBookedCounts.put((UUID) row[0], ((Number) row[1]).longValue());
            }
        }

        List<EventRow> rows = new ArrayList<>(events.size());
        for (Event event : events) {
            UUID id = event.getId();
            Map<RegistrationStatus, Long> rMap = regCounts.getOrDefault(id, Map.of());
            long confirmedReg = rMap.getOrDefault(RegistrationStatus.CONFIRMED, 0L);
            long cancelledReg = rMap.getOrDefault(RegistrationStatus.CANCELLED, 0L);
            long offers = activeOffers.getOrDefault(id, 0L);
            EventStatus effectiveStatus = resolveEffectiveStatus(event, confirmedReg, offers, now);

            Map<WaitingListStatus, Long> wMap = waitingCounts.getOrDefault(id, Map.of());
            FeedbackAgg fb = feedbackAggs.getOrDefault(id, FeedbackAgg.EMPTY);
            Map<FeedbackStatus, Long> fbStatus = feedbackStatusCounts.getOrDefault(id, Map.of());

            Map<SentimentType, Long> sCounts = new EnumMap<>(SentimentType.class);
            for (SentimentType type : SentimentType.values()) {
                sCounts.put(type, sentimentByEvent.getOrDefault(id, Map.of()).getOrDefault(type, 0L));
            }

            rows.add(new EventRow(
                    event,
                    effectiveStatus,
                    confirmedReg,
                    cancelledReg,
                    usedTicketCounts.getOrDefault(id, 0L),
                    favoriteCounts.getOrDefault(id, 0L),
                    wMap.getOrDefault(WaitingListStatus.WAITING, 0L),
                    wMap.getOrDefault(WaitingListStatus.OFFERED, 0L),
                    wMap.getOrDefault(WaitingListStatus.CONFIRMED, 0L),
                    wMap.getOrDefault(WaitingListStatus.EXPIRED, 0L),
                    wMap.getOrDefault(WaitingListStatus.CANCELLED, 0L),
                    fb.publishedCount(),
                    fbStatus.getOrDefault(FeedbackStatus.HIDDEN, 0L),
                    fbStatus.getOrDefault(FeedbackStatus.DELETED, 0L),
                    fb.overallSum(),
                    fb.orgSum(),
                    fb.actSum(),
                    fb.venueSum(),
                    fb.staffSum(),
                    sCounts
            ));
        }

        return new AnalyticsDataset(rows, eventIds, sessions, sessionBookedCounts, now);
    }

    private AggregateBucket aggregateRows(List<EventRow> rows) {
        long opCap = 0L;
        long opConf = 0L;
        long totalConf = 0L;
        long compConf = 0L;
        long checkedIn = 0L;
        long favs = 0L;
        long fbCount = 0L;
        double ratingSum = 0.0;

        for (EventRow r : rows) {
            totalConf += r.confirmedRegistrations();
            favs += r.favoritesCount();
            fbCount += r.publishedFeedbackCount();
            ratingSum += r.overallRatingSum();
            if (r.effectiveStatus() != EventStatus.CANCELLED && r.effectiveStatus() != EventStatus.POSTPONED) {
                opCap += r.event().getCapacity();
                opConf += r.confirmedRegistrations();
            }
            if (r.effectiveStatus() == EventStatus.COMPLETED) {
                compConf += r.confirmedRegistrations();
                checkedIn += r.checkedInCount();
            }
        }
        return new AggregateBucket(opCap, opConf, totalConf, compConf, checkedIn, favs, fbCount, ratingSum);
    }

    private String formatPeriodKey(LocalDate date, AnalyticsGranularity granularity) {
        return switch (granularity) {
            case DAY -> date.toString();
            case WEEK -> {
                WeekFields wf = WeekFields.ISO;
                int week = date.get(wf.weekOfWeekBasedYear());
                int year = date.get(wf.weekBasedYear());
                yield String.format("%d-W%02d", year, week);
            }
            case MONTH -> String.format("%d-%02d", date.getYear(), date.getMonthValue());
            case YEAR -> String.valueOf(date.getYear());
        };
    }

    private EventStatus resolveEffectiveStatus(Event event, long confirmed, long activeOffers, ZonedDateTime now) {
        if (event.getStatus() == EventStatus.CANCELLED || event.getStatus() == EventStatus.POSTPONED) {
            return event.getStatus();
        }
        if (event.getStatus() == EventStatus.COMPLETED || hasEventEnded(event, now)) {
            return EventStatus.COMPLETED;
        }
        if (confirmed + activeOffers >= event.getCapacity()) {
            return EventStatus.FULL;
        }
        return event.getStatus();
    }

    private SessionStatus resolveSessionStatus(EventSession session, ZonedDateTime now) {
        Event event = session.getEvent();
        if (session.getStatus() == SessionStatus.CANCELLED || event.getStatus() == EventStatus.CANCELLED) {
            return SessionStatus.CANCELLED;
        }
        if (event.getStatus() == EventStatus.POSTPONED) {
            return SessionStatus.SCHEDULED;
        }
        if (event.getStatus() == EventStatus.COMPLETED || event.getDate().isBefore(now.toLocalDate())) {
            return SessionStatus.COMPLETED;
        }
        if (event.getDate().isEqual(now.toLocalDate()) && !now.toLocalTime().isBefore(session.getEndTime())) {
            return SessionStatus.COMPLETED;
        }
        return SessionStatus.SCHEDULED;
    }

    private boolean hasEventEnded(Event event, ZonedDateTime now) {
        LocalDate today = now.toLocalDate();
        if (event.getDate().isBefore(today)) {
            return true;
        }
        if (event.getDate().isEqual(today)) {
            Matcher matcher = TIME_RANGE_PATTERN.matcher(event.getTimeRange().trim());
            if (matcher.matches()) {
                LocalTime end = LocalTime.of(Integer.parseInt(matcher.group(3)), Integer.parseInt(matcher.group(4)));
                return !now.toLocalTime().isBefore(end);
            }
        }
        return false;
    }

    private int validateLimit(int limit) {
        if (limit < 1 || limit > MAX_LIMIT) {
            throw new BusinessException("INVALID_LIMIT", "Limit must be between 1 and " + MAX_LIMIT + ".");
        }
        return limit;
    }

    private double percentage(long numerator, long denominator) {
        if (denominator <= 0) {
            return 0.0;
        }
        return round2((numerator * 100.0) / denominator);
    }

    private double average(double sum, long count) {
        if (count <= 0) {
            return 0.0;
        }
        return round2(sum / count);
    }

    private double round2(double value) {
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            return 0.0;
        }
        return Math.round(value * 100.0) / 100.0;
    }

    private String normalizeText(String value) {
        return value == null ? "" : value.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    private ZonedDateTime currentDateTime() {
        ZoneId zoneId = ZoneId.of(timezone);
        return clock != null ? ZonedDateTime.now(clock).withZoneSameInstant(zoneId) : ZonedDateTime.now(zoneId);
    }

    void setClock(Clock clock) {
        this.clock = clock;
    }

    record AnalyticsDataset(
            List<EventRow> rows,
            List<UUID> eventIds,
            List<EventSession> sessions,
            Map<UUID, Long> sessionBookedCounts,
            ZonedDateTime now
    ) {
    }

    record EventRow(
            Event event,
            EventStatus effectiveStatus,
            long confirmedRegistrations,
            long cancelledRegistrations,
            long checkedInCount,
            long favoritesCount,
            long waitingCount,
            long offeredCount,
            long convertedWaitingCount,
            long expiredWaitingCount,
            long cancelledWaitingCount,
            long publishedFeedbackCount,
            long hiddenFeedbackCount,
            long deletedFeedbackCount,
            double overallRatingSum,
            double organizationRatingSum,
            double activitiesRatingSum,
            double venueRatingSum,
            double staffRatingSum,
            Map<SentimentType, Long> sentimentCounts
    ) {
    }

    private record FeedbackAgg(
            long publishedCount,
            double overallSum,
            double orgSum,
            double actSum,
            double venueSum,
            double staffSum
    ) {
        static final FeedbackAgg EMPTY = new FeedbackAgg(0, 0, 0, 0, 0, 0);
    }

    private record AggregateBucket(
            long operationalCapacity,
            long operationalConfirmed,
            long totalConfirmed,
            long completedConfirmed,
            long checkedInCount,
            long favoritesCount,
            long feedbackCount,
            double ratingSum
    ) {
    }
}
