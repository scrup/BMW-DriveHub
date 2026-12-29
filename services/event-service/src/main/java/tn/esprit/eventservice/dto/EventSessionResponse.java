package tn.esprit.eventservice.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import tn.esprit.eventservice.enums.SessionStatus;
import tn.esprit.eventservice.enums.SessionType;

import java.time.Instant;
import java.time.LocalTime;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EventSessionResponse {

    private UUID id;
    private UUID eventId;
    private String title;
    private String description;
    private SessionType type;

    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "HH:mm")
    private LocalTime startTime;

    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "HH:mm")
    private LocalTime endTime;

    private String location;
    private String speaker;
    private Integer capacity;
    private Boolean bookingRequired;
    private SessionStatus status;
    private long bookedCount;
    private long availableSpots;
    private boolean bookedByCurrentUser;
    private Instant createdAt;
    private Instant updatedAt;
}
