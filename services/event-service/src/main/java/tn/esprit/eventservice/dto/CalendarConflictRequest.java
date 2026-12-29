package tn.esprit.eventservice.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CalendarConflictRequest {

    @NotNull(message = "Event date is required")
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd")
    private LocalDate date;

    @NotBlank(message = "Event hours are required")
    @Size(min = 3, max = 50, message = "Event hours must be between 3 and 50 characters")
    private String timeRange;

    @NotBlank(message = "City is required")
    @Size(min = 2, max = 100, message = "City must be between 2 and 100 characters")
    private String city;

    @NotBlank(message = "Venue name is required")
    @Size(min = 3, max = 200, message = "Venue name must be between 3 and 200 characters")
    private String location;

    /**
     * Optional UUID to exclude when checking conflicts for an event being edited.
     */
    private UUID excludeEventId;
}
