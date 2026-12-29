package tn.esprit.eventservice.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class FeedbackReplyRequest {

    @NotBlank(message = "Reply text is required")
    @Size(min = 2, max = 2000, message = "Reply must be between 2 and 2000 characters")
    private String reply;

    @JsonIgnore
    @Schema(hidden = true)
    private String adminId;
}
