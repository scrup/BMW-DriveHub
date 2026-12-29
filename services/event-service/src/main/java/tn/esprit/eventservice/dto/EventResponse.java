package tn.esprit.eventservice.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import tn.esprit.eventservice.enums.EventCategory;
import tn.esprit.eventservice.enums.EventStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Public event response aligned with the frontend {@code BmwEvent} contract.
 * <p>
 * Security note: {@code registeredUserIds} exposes user identifiers and its
 * visibility must be restricted/filtered in the upcoming security layer.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EventResponse {

    private UUID id;
    private String title;
    private EventCategory category;
    private EventStatus status;

    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd")
    private LocalDate date;

    private String timeRange;
    private String location;
    private String city;

    private EventCoordinates coordinates;
    private Integer capacity;
    private long registeredCount;

    @Builder.Default
    private List<String> registeredUserIds = new ArrayList<>();

    @Builder.Default
    private List<String> featuredModels = new ArrayList<>();

    private String imageUrl;
    private String description;

    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Instant createdAt;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String cancellationReason;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Instant cancelledAt;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String postponementReason;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Instant postponedAt;
}
