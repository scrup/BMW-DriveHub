package tn.esprit.eventservice.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import tn.esprit.eventservice.enums.FeedbackStatus;

import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class FeedbackEligibilityResponse {

    private boolean eligible;
    private String reasonCode;
    private String message;
    private UUID existingFeedbackId;
    private FeedbackStatus existingFeedbackStatus;
}
