package tn.esprit.eventservice.mapper;

import org.springframework.stereotype.Component;
import tn.esprit.eventservice.dto.WaitingListEntryResponse;
import tn.esprit.eventservice.entity.WaitingListEntry;

import java.util.Objects;
import java.util.UUID;

@Component
public class WaitingListMapper {

    public WaitingListEntryResponse toResponse(WaitingListEntry entry, Long position) {
        Objects.requireNonNull(entry, "WaitingListEntry must not be null");
        UUID eventId = entry.getEvent() != null ? entry.getEvent().getId() : null;

        return WaitingListEntryResponse.builder()
                .id(entry.getId())
                .eventId(eventId)
                .userId(entry.getUserId())
                .status(entry.getStatus())
                .position(position)
                .joinedAt(entry.getJoinedAt())
                .offeredAt(entry.getOfferedAt())
                .expiresAt(entry.getExpiresAt())
                .build();
    }
}
