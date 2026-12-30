package tn.esprit.eventservice.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import tn.esprit.eventservice.enums.EventAction;
import tn.esprit.eventservice.enums.EventStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EventHistoryResponse {

    private UUID id;
    private UUID eventId;
    private EventAction action;
    private EventStatus previousStatus;
    private EventStatus newStatus;

    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd")
    private LocalDate previousDate;

    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd")
    private LocalDate newDate;

    private String previousTimeRange;
    private String newTimeRange;
    private String reason;
    private String performedBy;

    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Instant performedAt;
}
