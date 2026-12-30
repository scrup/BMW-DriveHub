package tn.esprit.eventservice.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonSetter;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import tn.esprit.eventservice.enums.EventCategory;
import tn.esprit.eventservice.enums.EventStatus;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EventRequest {

    @NotBlank(message = "Event title is required")
    @Size(min = 4, max = 200, message = "Event title must be between 4 and 200 characters")
    private String title;

    @NotNull(message = "Event category is required")
    private EventCategory category;

    @NotNull(message = "Event status is required")
    private EventStatus status;

    @NotNull(message = "Event date is required")
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd")
    private LocalDate date;

    @NotBlank(message = "Provide event hours")
    @Size(min = 3, max = 50, message = "Event hours must be between 3 and 50 characters")
    private String timeRange;

    @NotBlank(message = "Venue name is required")
    @Size(min = 3, max = 200, message = "Venue name must be between 3 and 200 characters")
    private String location;

    @NotBlank(message = "City is required")
    @Size(min = 2, max = 100, message = "City must be between 2 and 100 characters")
    private String city;

    private EventCoordinates coordinates;

    @JsonIgnore
    private boolean coordinatesSpecified;

    @JsonSetter("coordinates")
    public void setCoordinates(EventCoordinates coordinates) {
        this.coordinates = coordinates;
        this.coordinatesSpecified = true;
    }

    @NotNull(message = "Guest capacity is required")
    @Min(value = 5, message = "Minimum capacity is 5 guests")
    private Integer capacity;

    @NotEmpty(message = "List featured BMW models")
    @Builder.Default
    private List<@NotBlank(message = "Featured model name cannot be blank") @Size(min = 2, max = 120, message = "Featured model name must be between 2 and 120 characters") String> featuredModels = new ArrayList<>();

    @NotBlank(message = "Event banner image is required")
    @Size(max = 500, message = "Event banner image URL must not exceed 500 characters")
    private String imageUrl;

    @NotBlank(message = "Provide event description")
    @Size(min = 12, message = "Event description must be at least 12 characters")
    private String description;
}
