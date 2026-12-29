package tn.esprit.eventservice.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import tn.esprit.eventservice.enums.EventStatus;

import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EventImpactResponse {

    private UUID eventId;
    private EventStatus currentStatus;
    private long confirmedRegistrations;
    private long activeTickets;
    private long usedTickets;
    private long waitingEntries;
    private long offeredEntries;
}
