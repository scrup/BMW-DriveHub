package tn.esprit.eventservice.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AnalyticsTimeseriesPoint {

    private String period;
    private long eventsCount;
    private long confirmedRegistrations;
    private long checkedInCount;
    private long favoritesCount;
    private long publishedFeedbackCount;
    private double averageRating;
}
