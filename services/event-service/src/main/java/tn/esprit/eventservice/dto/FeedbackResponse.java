package tn.esprit.eventservice.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import tn.esprit.eventservice.enums.FeedbackStatus;
import tn.esprit.eventservice.enums.SentimentType;

import java.time.Instant;
import java.util.UUID;

/**
 * Public and personal feedback DTO. Deliberately omits private identifiers
 * (userId, registrationId, ticketCode) and internal moderation metadata.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class FeedbackResponse {

    private UUID id;
    private UUID eventId;
    private String eventTitle;
    private Integer overallRating;
    private Integer organizationRating;
    private Integer activitiesRating;
    private Integer venueRating;
    private Integer staffRating;
    private String comment;
    private SentimentType sentiment;
    private Double sentimentScore;
    private String sentimentMethod;
    private FeedbackStatus status;
    private String adminReply;
    private Instant repliedAt;
    private Instant createdAt;
    private Instant updatedAt;
}
