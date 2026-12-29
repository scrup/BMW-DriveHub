package tn.esprit.eventservice.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import tn.esprit.eventservice.enums.EventCategory;
import tn.esprit.eventservice.enums.EventStatus;
import tn.esprit.eventservice.enums.SentimentType;

import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EventAnalyticsResponse {

    private UUID eventId;
    private String title;
    private EventCategory category;
    private String city;

    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd")
    private LocalDate date;

    private EventStatus effectiveStatus;
    private int capacity;
    private long confirmedRegistrations;
    private long cancelledRegistrations;
    private double fillRate;
    private boolean completed;
    private long checkedInCount;
    private long noShowCount;
    private double attendanceRate;
    private double noShowRate;
    private long favoritesCount;
    private long waitingCount;
    private long offeredCount;
    private long convertedWaitingCount;
    private long expiredWaitingCount;
    private long sessionCount;
    private long sessionBookingsCount;
    private long publishedFeedbackCount;
    private double averageOverallRating;
    private Map<SentimentType, Long> sentimentCounts;
}
