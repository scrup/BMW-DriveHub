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
public class CityAnalyticsResponse {

    private String city;
    private long eventsCount;
    private long operationalCapacity;
    private long confirmedRegistrations;
    private double fillRate;
    private long checkedInCount;
    private double attendanceRate;
    private long favoritesCount;
    private long publishedFeedbackCount;
    private double averageRating;
}
