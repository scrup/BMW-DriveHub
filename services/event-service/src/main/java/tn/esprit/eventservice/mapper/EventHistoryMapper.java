package tn.esprit.eventservice.mapper;

import org.springframework.stereotype.Component;
import tn.esprit.eventservice.dto.EventHistoryResponse;
import tn.esprit.eventservice.entity.EventHistory;

import java.util.Objects;
import java.util.UUID;

@Component
public class EventHistoryMapper {

    public EventHistoryResponse toResponse(EventHistory history) {
        Objects.requireNonNull(history, "EventHistory must not be null");
        UUID eventId = history.getEvent() != null ? history.getEvent().getId() : null;

        return EventHistoryResponse.builder()
                .id(history.getId())
                .eventId(eventId)
                .action(history.getAction())
                .previousStatus(history.getPreviousStatus())
                .newStatus(history.getNewStatus())
                .previousDate(history.getPreviousDate())
                .newDate(history.getNewDate())
                .previousTimeRange(history.getPreviousTimeRange())
                .newTimeRange(history.getNewTimeRange())
                .reason(history.getReason())
                .performedBy(history.getPerformedBy())
                .performedAt(history.getPerformedAt())
                .build();
    }
}
