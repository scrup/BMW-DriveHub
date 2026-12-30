package tn.esprit.eventservice.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import tn.esprit.eventservice.config.RecommendationProperties;
import tn.esprit.eventservice.dto.RecommendationReason;
import tn.esprit.eventservice.dto.RecommendationScoreBreakdown;
import tn.esprit.eventservice.entity.Event;
import tn.esprit.eventservice.enums.EventCategory;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Deterministic Content-Based Filtering scoring service.
 * <p>
 * Computes an explainable relevance score in [0, 100] from normalized [0, 1] components.
 * This is a rule-based heuristic algorithm, not a trained ML model.
 */
@Service
@RequiredArgsConstructor
public class RecommendationScoringService {

    private final RecommendationProperties properties;

    public record UserProfile(
            boolean personalized,
            long favoriteCount,
            long confirmedRegistrationCount,
            long attendedEventCount,
            long publishedFeedbackCount,
            Map<EventCategory, Double> categoryScores,
            Map<String, Double> modelScores,
            Map<String, Double> cityScores,
            Set<EventCategory> favoriteCategories,
            Set<EventCategory> attendedCategories,
            Set<String> positiveModelTokens,
            Set<String> preferredCities,
            Set<EventCategory> dislikedCategories
    ) {
        public static UserProfile empty() {
            return new UserProfile(
                    false, 0, 0, 0, 0,
                    new EnumMap<>(EventCategory.class),
                    Map.of(), Map.of(),
                    Set.of(), Set.of(), Set.of(), Set.of(), Set.of()
            );
        }
    }

    public record EventSignals(
            long confirmedCount,
            long activeOffers,
            long favoriteCount,
            long recentRegistrations,
            long recentFavorites
    ) {
    }

    public record ScoredEvent(
            double score,
            boolean personalized,
            List<RecommendationReason> reasons,
            RecommendationScoreBreakdown breakdown
    ) {
    }

    public ScoredEvent scorePersonalized(
            Event event,
            UserProfile profile,
            EventSignals signals,
            long maxFavoritesInPool,
            LocalDate today
    ) {
        double categoryNorm = computeCategoryAffinity(event.getCategory(), profile);
        double modelNorm = computeModelAffinity(event.getFeaturedModels(), profile);
        double historyNorm = computeHistoryAffinity(event, profile);
        double cityNorm = computeCityAffinity(event.getCity(), profile);
        double popularityNorm = computePopularity(event, signals, maxFavoritesInPool);
        double availabilityNorm = computeAvailabilityAndTiming(event, signals, today);

        RecommendationProperties.Weights w = properties.getWeights();

        double totalWeight = 0.0;
        double weightedSum = 0.0;

        if (!profile.categoryScores().isEmpty()) {
            weightedSum += w.getCategory() * categoryNorm;
            totalWeight += w.getCategory();
        }
        if (!profile.modelScores().isEmpty()) {
            weightedSum += w.getModel() * modelNorm;
            totalWeight += w.getModel();
        }
        if (profile.attendedEventCount() > 0 || profile.publishedFeedbackCount() > 0) {
            weightedSum += w.getHistory() * historyNorm;
            totalWeight += w.getHistory();
        }
        if (!profile.cityScores().isEmpty()) {
            weightedSum += w.getCity() * cityNorm;
            totalWeight += w.getCity();
        }

        // Popularity and availability/timing are always available.
        weightedSum += w.getPopularity() * popularityNorm;
        totalWeight += w.getPopularity();
        weightedSum += w.getAvailability() * availabilityNorm;
        totalWeight += w.getAvailability();

        double score = totalWeight > 0.0 ? round2((weightedSum / totalWeight) * 100.0) : 0.0;
        score = Math.max(0.0, Math.min(100.0, score));

        List<RecommendationReason> reasons = new ArrayList<>();
        if (profile.favoriteCategories().contains(event.getCategory()) && categoryNorm >= 0.5) {
            reasons.add(new RecommendationReason("FAVORITE_CATEGORY", "Matches your favorite event category."));
        }
        if (modelNorm >= 0.5 && hasMatchingModel(event.getFeaturedModels(), profile.positiveModelTokens())) {
            reasons.add(new RecommendationReason("PREFERRED_MODELS", "Features BMW models you like."));
        }
        if (profile.attendedCategories().contains(event.getCategory()) && historyNorm >= 0.55) {
            reasons.add(new RecommendationReason("PAST_ATTENDANCE", "Similar to events you attended."));
        }
        if (cityNorm >= 0.5 && profile.preferredCities().contains(normalizeToken(event.getCity()))) {
            reasons.add(new RecommendationReason("PREFERRED_CITY", "Matches your preferred city."));
        }
        if (popularityNorm >= 0.5) {
            reasons.add(new RecommendationReason("POPULAR_EVENT", "Popular upcoming event."));
        }
        long availableSpots = Math.max(0L, event.getCapacity() - signals.confirmedCount() - signals.activeOffers());
        if (availableSpots > 0) {
            reasons.add(new RecommendationReason("AVAILABLE_SPOTS", "Available registration spots."));
        }

        RecommendationScoreBreakdown breakdown = RecommendationScoreBreakdown.builder()
                .categoryAffinity(round3(categoryNorm))
                .modelAffinity(round3(modelNorm))
                .historyAffinity(round3(historyNorm))
                .cityAffinity(round3(cityNorm))
                .popularityScore(round3(popularityNorm))
                .availabilityAndTimingScore(round3(availabilityNorm))
                .build();

        return new ScoredEvent(score, true, reasons, breakdown);
    }

    public ScoredEvent scoreColdStart(
            Event event,
            EventSignals signals,
            long maxFavoritesInPool,
            LocalDate today
    ) {
        double popularityNorm = computePopularity(event, signals, maxFavoritesInPool);
        double availabilityNorm = computeAvailabilityAndTiming(event, signals, today);

        RecommendationProperties.Weights w = properties.getWeights();
        double weightSum = w.getPopularity() + w.getAvailability();
        double score = weightSum > 0.0
                ? round2(((w.getPopularity() * popularityNorm + w.getAvailability() * availabilityNorm) / weightSum) * 100.0)
                : 0.0;

        List<RecommendationReason> reasons = new ArrayList<>();
        if (popularityNorm >= 0.35) {
            reasons.add(new RecommendationReason("POPULAR_UPCOMING", "Popular upcoming event."));
        }
        long availableSpots = Math.max(0L, event.getCapacity() - signals.confirmedCount() - signals.activeOffers());
        if (availableSpots > 0) {
            reasons.add(new RecommendationReason("AVAILABLE_SPOTS", "Available registration spots."));
        }

        RecommendationScoreBreakdown breakdown = RecommendationScoreBreakdown.builder()
                .categoryAffinity(0.0)
                .modelAffinity(0.0)
                .historyAffinity(0.0)
                .cityAffinity(0.0)
                .popularityScore(round3(popularityNorm))
                .availabilityAndTimingScore(round3(availabilityNorm))
                .build();

        return new ScoredEvent(score, false, reasons, breakdown);
    }

    public ScoredEvent scoreSimilarity(
            Event reference,
            Event candidate,
            EventSignals candidateSignals,
            LocalDate today
    ) {
        double categoryMatch = reference.getCategory() == candidate.getCategory() ? 1.0 : 0.0;
        double modelOverlap = computeJaccard(reference.getFeaturedModels(), candidate.getFeaturedModels());
        double locationMatch = normalizeToken(reference.getCity()).equals(normalizeToken(candidate.getCity())) ? 1.0 : 0.0;
        double timing = computeAvailabilityAndTiming(candidate, candidateSignals, today);

        double score = round2((0.45 * categoryMatch + 0.35 * modelOverlap + 0.15 * locationMatch + 0.05 * timing) * 100.0);

        List<RecommendationReason> reasons = new ArrayList<>();
        if (categoryMatch > 0.0) {
            reasons.add(new RecommendationReason("SAME_CATEGORY", "Same event category."));
        }
        if (modelOverlap > 0.0) {
            reasons.add(new RecommendationReason("SHARED_MODELS", "Features similar BMW models."));
        }
        if (locationMatch > 0.0) {
            reasons.add(new RecommendationReason("SAME_CITY", "Located in the same city."));
        }

        RecommendationScoreBreakdown breakdown = RecommendationScoreBreakdown.builder()
                .categoryAffinity(round3(categoryMatch))
                .modelAffinity(round3(modelOverlap))
                .historyAffinity(0.0)
                .cityAffinity(round3(locationMatch))
                .popularityScore(0.0)
                .availabilityAndTimingScore(round3(timing))
                .build();

        return new ScoredEvent(score, false, reasons, breakdown);
    }

    public ScoredEvent scoreTrending(
            Event event,
            EventSignals signals,
            long maxTrendingRaw,
            LocalDate today
    ) {
        double raw = signals.recentFavorites() * 2.0 + signals.recentRegistrations() * 3.0;
        double fillRate = event.getCapacity() > 0
                ? Math.min(1.0, (double) (signals.confirmedCount() + signals.activeOffers()) / event.getCapacity())
                : 0.0;
        double recentNorm = maxTrendingRaw > 0 ? Math.min(1.0, raw / maxTrendingRaw) : 0.0;
        double popularity = 0.75 * recentNorm + 0.25 * fillRate;
        double timing = computeAvailabilityAndTiming(event, signals, today);
        double score = round2((0.85 * popularity + 0.15 * timing) * 100.0);

        List<RecommendationReason> reasons = new ArrayList<>();
        if (signals.recentFavorites() > 0 || signals.recentRegistrations() > 0) {
            reasons.add(new RecommendationReason("TRENDING_RECENT", "Popular upcoming event."));
        }
        long availableSpots = Math.max(0L, event.getCapacity() - signals.confirmedCount() - signals.activeOffers());
        if (availableSpots > 0) {
            reasons.add(new RecommendationReason("AVAILABLE_SPOTS", "Available registration spots."));
        }

        RecommendationScoreBreakdown breakdown = RecommendationScoreBreakdown.builder()
                .categoryAffinity(0.0)
                .modelAffinity(0.0)
                .historyAffinity(0.0)
                .cityAffinity(0.0)
                .popularityScore(round3(popularity))
                .availabilityAndTimingScore(round3(timing))
                .build();

        return new ScoredEvent(score, false, reasons, breakdown);
    }

    private double computeCategoryAffinity(EventCategory category, UserProfile profile) {
        if (profile.categoryScores().isEmpty()) {
            return 0.0;
        }
        double raw = profile.categoryScores().getOrDefault(category, 0.0);
        return clamp01(raw);
    }

    private double computeModelAffinity(List<String> models, UserProfile profile) {
        if (models == null || models.isEmpty() || profile.modelScores().isEmpty()) {
            return 0.0;
        }
        double best = 0.0;
        double sum = 0.0;
        int matched = 0;
        for (String model : models) {
            String key = normalizeToken(model);
            if (key.isEmpty()) {
                continue;
            }
            Double val = profile.modelScores().get(key);
            if (val != null) {
                double clamped = clamp01(val);
                best = Math.max(best, clamped);
                sum += clamped;
                matched++;
            }
        }
        if (matched == 0) {
            return 0.0;
        }
        return clamp01(0.6 * best + 0.4 * (sum / matched));
    }

    private double computeHistoryAffinity(Event event, UserProfile profile) {
        double cat = profile.categoryScores().getOrDefault(event.getCategory(), 0.0);
        if (profile.dislikedCategories().contains(event.getCategory()) && cat <= 0.25) {
            return 0.0;
        }
        double attendedBonus = profile.attendedCategories().contains(event.getCategory()) ? 0.35 : 0.0;
        return clamp01(0.65 * clamp01(cat) + attendedBonus);
    }

    private double computeCityAffinity(String city, UserProfile profile) {
        if (profile.cityScores().isEmpty()) {
            return 0.0;
        }
        return clamp01(profile.cityScores().getOrDefault(normalizeToken(city), 0.0));
    }

    private double computePopularity(Event event, EventSignals signals, long maxFavoritesInPool) {
        double fillRate = event.getCapacity() > 0
                ? Math.min(1.0, (double) (signals.confirmedCount() + signals.activeOffers()) / event.getCapacity())
                : 0.0;
        double favNorm = maxFavoritesInPool > 0
                ? Math.min(1.0, (double) signals.favoriteCount() / maxFavoritesInPool)
                : 0.0;
        return clamp01(0.5 * fillRate + 0.5 * favNorm);
    }

    private double computeAvailabilityAndTiming(Event event, EventSignals signals, LocalDate today) {
        long availableSpots = Math.max(0L, event.getCapacity() - signals.confirmedCount() - signals.activeOffers());
        double availabilityRatio = event.getCapacity() > 0
                ? Math.min(1.0, (double) availableSpots / event.getCapacity())
                : 0.0;
        long daysUntil = Math.max(0L, ChronoUnit.DAYS.between(today, event.getDate()));
        double proximity = 1.0 / (1.0 + (daysUntil / 30.0));
        return clamp01(0.4 * availabilityRatio + 0.6 * proximity);
    }

    private boolean hasMatchingModel(List<String> models, Set<String> preferredTokens) {
        if (models == null || preferredTokens.isEmpty()) {
            return false;
        }
        for (String model : models) {
            if (preferredTokens.contains(normalizeToken(model))) {
                return true;
            }
        }
        return false;
    }

    private double computeJaccard(List<String> a, List<String> b) {
        if (a == null || a.isEmpty() || b == null || b.isEmpty()) {
            return 0.0;
        }
        Map<String, Boolean> setA = new HashMap<>();
        for (String item : a) {
            String t = normalizeToken(item);
            if (!t.isEmpty()) {
                setA.put(t, Boolean.TRUE);
            }
        }
        Map<String, Boolean> setB = new HashMap<>();
        for (String item : b) {
            String t = normalizeToken(item);
            if (!t.isEmpty()) {
                setB.put(t, Boolean.TRUE);
            }
        }
        if (setA.isEmpty() || setB.isEmpty()) {
            return 0.0;
        }
        long intersection = setA.keySet().stream().filter(setB::containsKey).count();
        long union = setA.size() + setB.size() - intersection;
        return union > 0 ? (double) intersection / union : 0.0;
    }

    public static String normalizeToken(String raw) {
        if (raw == null) {
            return "";
        }
        return raw.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    private double clamp01(double value) {
        return Math.max(0.0, Math.min(1.0, value));
    }

    private double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    private double round3(double value) {
        return Math.round(value * 1000.0) / 1000.0;
    }
}
