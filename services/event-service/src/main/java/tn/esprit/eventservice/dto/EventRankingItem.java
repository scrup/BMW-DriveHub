package tn.esprit.eventservice.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import tn.esprit.eventservice.enums.EventCategory;
import tn.esprit.eventservice.enums.EventStatus;

import java.time.LocalDate;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EventRankingItem {

    private UUID eventId;
    private String title;
    private EventCategory category;
    private String city;

    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd")
    private LocalDate date;

    private EventStatus effectiveStatus;
    private double metricValue;
    private long confirmedRegistrations;
    private int capacity;
    private double fillRate;
    private long favoritesCount;
    private long checkedInCount;
    private double attendanceRate;
    private double averageRating;
}
