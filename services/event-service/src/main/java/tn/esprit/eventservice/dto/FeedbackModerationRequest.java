package tn.esprit.eventservice.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import tn.esprit.eventservice.enums.ModerationAction;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class FeedbackModerationRequest {

    @NotNull(message = "Moderation action is required")
    private ModerationAction action;

    @Size(max = 500, message = "Moderation reason must not exceed 500 characters")
    private String reason;

    @JsonIgnore
    @Schema(hidden = true)
    private String adminId;
}
