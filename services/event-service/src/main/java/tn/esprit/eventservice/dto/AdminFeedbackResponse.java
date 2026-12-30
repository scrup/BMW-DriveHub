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
 * Administrative feedback DTO exposing moderation and ownership metadata
 * strictly for ADMIN endpoints.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AdminFeedbackResponse {

    private UUID id;
    private UUID eventId;
    private String eventTitle;
    private UUID registrationId;
    private String userId;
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
    private String repliedBy;
    private Instant repliedAt;
    private String moderationReason;
    private String moderatedBy;
    private Instant moderatedAt;
    private Instant createdAt;
    private Instant updatedAt;
}
