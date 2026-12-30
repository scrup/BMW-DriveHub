package tn.esprit.eventservice.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import tn.esprit.eventservice.enums.SentimentType;

import java.util.Map;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class FeedbackAnalyticsResponse {

    private long publishedCount;
    private long hiddenCount;
    private long deletedCount;
    private double averageOverallRating;
    private double averageOrganizationRating;
    private double averageActivitiesRating;
    private double averageVenueRating;
    private double averageStaffRating;
    private Map<Integer, Long> ratingDistribution;
    private Map<SentimentType, Long> sentimentCounts;
    private Map<SentimentType, Double> sentimentPercentages;
    private double responseRate;
}
