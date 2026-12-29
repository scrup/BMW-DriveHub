package tn.esprit.eventservice.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import tn.esprit.eventservice.enums.WaitingListStatus;

import java.time.Instant;
import java.util.UUID;

/**
 * Waiting list entry DTO.
 * <p>
 * {@code position} is 1-based for {@code WAITING} entries (FIFO by {@code joinedAt}, then {@code id}),
 * and {@code null} for non-queued statuses ({@code OFFERED}, {@code CONFIRMED}, {@code EXPIRED}, {@code CANCELLED}).
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class WaitingListEntryResponse {

    private UUID id;
    private UUID eventId;
    private String userId;
    private WaitingListStatus status;
    private Long position;

    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Instant joinedAt;

    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Instant offeredAt;

    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Instant expiresAt;
}
