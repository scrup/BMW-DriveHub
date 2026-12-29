package tn.esprit.eventservice.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import tn.esprit.eventservice.enums.EventStatus;

import java.time.LocalDate;
import java.util.List;

/**
 * Request DTO for rescheduling a POSTPONED event.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RescheduleEventRequest {

    @NotNull(message = "New event date is required")
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd")
    private LocalDate newDate;

    @NotBlank(message = "New event hours are required")
    @Size(min = 3, max = 50, message = "Event hours must be between 3 and 50 characters")
    private String newTimeRange;

    @NotBlank(message = "A reason is required")
    @Size(min = 5, max = 500, message = "Reason must be between 5 and 500 characters")
    private String reason;

    @JsonIgnore
    @Schema(hidden = true)
    private String performedBy;

    /**
     * Optional desired reopening status (UPCOMING or REGISTRATION_OPEN).
     * Defaults to REGISTRATION_OPEN if omitted. Automatically becomes FULL if capacity is reached.
     */
    private EventStatus targetStatus;

    /**
     * Optional administrative adjustments for session times when rescheduling an event.
     */
    @Valid
    private List<SessionRescheduleAdjustment> sessionAdjustments;
}
