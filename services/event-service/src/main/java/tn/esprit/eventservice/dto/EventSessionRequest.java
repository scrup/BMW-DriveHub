package tn.esprit.eventservice.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import tn.esprit.eventservice.enums.SessionType;

import java.time.LocalTime;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EventSessionRequest {

    @NotBlank(message = "Session title is required")
    @Size(min = 3, max = 200, message = "Session title must be between 3 and 200 characters")
    private String title;

    @NotBlank(message = "Session description is required")
    @Size(min = 5, max = 5000, message = "Session description must be between 5 and 5000 characters")
    private String description;

    @NotNull(message = "Session type is required")
    private SessionType type;

    @NotNull(message = "Start time is required")
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "HH:mm")
    private LocalTime startTime;

    @NotNull(message = "End time is required")
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "HH:mm")
    private LocalTime endTime;

    @NotBlank(message = "Session location is required")
    @Size(min = 2, max = 200, message = "Session location must be between 2 and 200 characters")
    private String location;

    @Size(max = 150, message = "Speaker name must not exceed 150 characters")
    private String speaker;

    @NotNull(message = "Session capacity is required")
    @Min(value = 1, message = "Session capacity must be at least 1")
    private Integer capacity;

    @Builder.Default
    private Boolean bookingRequired = Boolean.TRUE;
}
