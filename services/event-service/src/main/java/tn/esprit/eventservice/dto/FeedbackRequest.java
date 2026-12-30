package tn.esprit.eventservice.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Request DTO for submitting or updating participant feedback.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class FeedbackRequest {

    @JsonIgnore
    @Schema(hidden = true)
    private String userId;

    @NotNull(message = "Overall rating is required")
    @Min(value = 1, message = "Overall rating must be between 1 and 5")
    @Max(value = 5, message = "Overall rating must be between 1 and 5")
    private Integer overallRating;

    @NotNull(message = "Organization rating is required")
    @Min(value = 1, message = "Organization rating must be between 1 and 5")
    @Max(value = 5, message = "Organization rating must be between 1 and 5")
    private Integer organizationRating;

    @NotNull(message = "Activities rating is required")
    @Min(value = 1, message = "Activities rating must be between 1 and 5")
    @Max(value = 5, message = "Activities rating must be between 1 and 5")
    private Integer activitiesRating;

    @NotNull(message = "Venue rating is required")
    @Min(value = 1, message = "Venue rating must be between 1 and 5")
    @Max(value = 5, message = "Venue rating must be between 1 and 5")
    private Integer venueRating;

    @NotNull(message = "Staff rating is required")
    @Min(value = 1, message = "Staff rating must be between 1 and 5")
    @Max(value = 5, message = "Staff rating must be between 1 and 5")
    private Integer staffRating;

    @Size(max = 2000, message = "Comment must not exceed 2000 characters")
    private String comment;
}
