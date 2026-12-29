package tn.esprit.eventservice.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import tn.esprit.eventservice.enums.EventStatus;

import java.util.Map;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AnalyticsOverviewResponse {

    private long totalEvents;
    private Map<EventStatus, Long> eventsByStatus;
    private long operationalCapacity;
    private long totalConfirmedRegistrations;
    private double overallFillRate;
    private long completedEventsCount;
    private long completedConfirmedRegistrations;
    private long checkedInCount;
    private long noShowCount;
    private double attendanceRate;
    private double noShowRate;
    private long totalFavorites;
    private long totalSessions;
    private long totalSessionBookings;
    private long publishedFeedbackCount;
    private double averageOverallRating;
}
