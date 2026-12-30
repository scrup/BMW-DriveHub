package tn.esprit.eventservice.config;

import jakarta.annotation.PostConstruct;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "event.recommendation")
@Getter
@Setter
public class RecommendationProperties {

    private Weights weights = new Weights();
    private int trendingWindowDays = 14;
    private int maxCandidates = 200;

    @PostConstruct
    public void validate() {
        int sum = weights.sum();
        if (sum != 100) {
            throw new IllegalStateException(
                    "Recommendation weights must sum to 100%, but summed to " + sum + "%."
            );
        }
        if (trendingWindowDays < 1) {
            throw new IllegalStateException("event.recommendation.trending-window-days must be at least 1.");
        }
        if (maxCandidates < 1) {
            throw new IllegalStateException("event.recommendation.max-candidates must be at least 1.");
        }
    }

    @Getter
    @Setter
    public static class Weights {
        private int category = 30;
        private int model = 25;
        private int history = 20;
        private int city = 10;
        private int popularity = 10;
        private int availability = 5;

        public int sum() {
            return category + model + history + city + popularity + availability;
        }
    }
}
