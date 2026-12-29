package tn.esprit.eventservice.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import tn.esprit.eventservice.enums.SentimentType;

import java.util.Map;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class FeedbackSummaryResponse {

    private UUID eventId;
    private long publishedCount;
    private double averageOverallRating;
    private double averageOrganizationRating;
    private double averageActivitiesRating;
    private double averageVenueRating;
    private double averageStaffRating;
    private Map<Integer, Long> ratingDistribution;
    private long checkedInCount;
    private double responseRate;
    private Map<SentimentType, Long> sentimentCounts;
    private Map<SentimentType, Double> sentimentPercentages;
    private long commentCount;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Long hiddenCount;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Long deletedCount;
}
