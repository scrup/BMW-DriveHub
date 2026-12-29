package tn.esprit.eventservice.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import tn.esprit.eventservice.enums.EventCategory;
import tn.esprit.eventservice.enums.EventStatus;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Calendar representation of an existing event, ready for FullCalendar integration.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CalendarEventResponse {

    private UUID id;
    private String title;
    private EventCategory category;
    private EventStatus status;

    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private OffsetDateTime startDateTime;

    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private OffsetDateTime endDateTime;

    private String location;
    private String city;
    private Integer capacity;
    private long registeredCount;
    private long reservedCount;
    private long availableSpots;

    @JsonProperty("isFavorite")
    private boolean favorite;

    @JsonProperty("isRegistered")
    private boolean registered;

    private String imageUrl;
}
