package tn.esprit.eventservice.service;

import org.junit.jupiter.api.Test;
import tn.esprit.eventservice.config.RecommendationProperties;
import tn.esprit.eventservice.entity.Event;
import tn.esprit.eventservice.enums.EventCategory;
import tn.esprit.eventservice.enums.EventStatus;
import tn.esprit.eventservice.service.RecommendationScoringService.EventSignals;
import tn.esprit.eventservice.service.RecommendationScoringService.ScoredEvent;
import tn.esprit.eventservice.service.RecommendationScoringService.UserProfile;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RecommendationScoringServiceTest {

    @Test
    void validatesWeightSumEquals100() {
        RecommendationProperties invalid = new RecommendationProperties();
        invalid.getWeights().setCategory(40);
        assertThatThrownBy(invalid::validate)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("sum to 100%");

        RecommendationProperties valid = new RecommendationProperties();
        valid.validate();
        assertThat(valid.getWeights().sum()).isEqualTo(100);
    }

    @Test
    void scoresPersonalizedColdStartAndSimilarDeterministically() {
        RecommendationProperties props = new RecommendationProperties();
        RecommendationScoringService service = new RecommendationScoringService(props);

        LocalDate today = LocalDate.of(2026, 12, 26);
        Event trackEvent = Event.builder()
                .id(UUID.randomUUID())
                .title("BMW M4 Track Day")
                .category(EventCategory.TRACK_EXPERIENCE)
                .status(EventStatus.REGISTRATION_OPEN)
                .date(today.plusDays(10))
                .timeRange("09:00 – 17:00")
                .location("Circuit")
                .city("Tunis")
                .capacity(20)
                .featuredModels(List.of("BMW M4 Competition", "BMW M3"))
                .imageUrl("https://example.com/a.jpg")
                .description("Track day")
                .build();

        EventSignals signals = new EventSignals(10, 2, 5, 4, 3);

        UserProfile profile = new UserProfile(
                true, 2, 1, 1, 1,
                Map.of(EventCategory.TRACK_EXPERIENCE, 1.0),
                Map.of("bmw m4 competition", 1.0),
                Map.of("tunis", 1.0),
                Set.of(EventCategory.TRACK_EXPERIENCE),
                Set.of(EventCategory.TRACK_EXPERIENCE),
                Set.of("bmw m4 competition"),
                Set.of("tunis"),
                Set.of()
        );

        ScoredEvent personalized = service.scorePersonalized(trackEvent, profile, signals, 5, today);
        assertThat(personalized.personalized()).isTrue();
        assertThat(personalized.score()).isBetween(75.0, 100.0);
        assertThat(personalized.reasons()).extracting("code")
                .contains("FAVORITE_CATEGORY", "PREFERRED_MODELS", "PAST_ATTENDANCE", "PREFERRED_CITY");

        // Verify exact weighted sum: 30*1 + 25*1 + 20*1 + 10*1 + 10*0.5 + 5*0.85 = 94.25
        EventSignals exactSignals = new EventSignals(0, 0, 5, 0, 0);
        ScoredEvent exact = service.scorePersonalized(trackEvent, profile, exactSignals, 5, today);
        assertThat(exact.breakdown().getPopularityScore()).isEqualTo(0.5);
        assertThat(exact.breakdown().getAvailabilityAndTimingScore()).isEqualTo(0.85);
        assertThat(exact.score()).isEqualTo(94.25);

        ScoredEvent coldStart = service.scoreColdStart(trackEvent, signals, 5, today);
        assertThat(coldStart.personalized()).isFalse();
        assertThat(coldStart.score()).isBetween(0.0, 100.0);
        assertThat(coldStart.reasons()).extracting("code")
                .contains("POPULAR_UPCOMING", "AVAILABLE_SPOTS");
    }
}
