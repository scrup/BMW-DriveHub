package tn.esprit.eventservice.mapper;

import org.springframework.stereotype.Component;
import tn.esprit.eventservice.dto.AdminFeedbackResponse;
import tn.esprit.eventservice.dto.FeedbackResponse;
import tn.esprit.eventservice.entity.Event;
import tn.esprit.eventservice.entity.EventFeedback;
import tn.esprit.eventservice.entity.Registration;

@Component
public class FeedbackMapper {

    public FeedbackResponse toPublicResponse(EventFeedback feedback) {
        Event event = feedback.getRegistration().getEvent();
        return FeedbackResponse.builder()
                .id(feedback.getId())
                .eventId(event.getId())
                .eventTitle(event.getTitle())
                .overallRating(feedback.getOverallRating())
                .organizationRating(feedback.getOrganizationRating())
                .activitiesRating(feedback.getActivitiesRating())
                .venueRating(feedback.getVenueRating())
                .staffRating(feedback.getStaffRating())
                .comment(feedback.getComment())
                .sentiment(feedback.getSentiment())
                .sentimentScore(feedback.getSentimentScore())
                .sentimentMethod(feedback.getSentimentMethod())
                .status(feedback.getStatus())
                .adminReply(feedback.getAdminReply())
                .repliedAt(feedback.getRepliedAt())
                .createdAt(feedback.getCreatedAt())
                .updatedAt(feedback.getUpdatedAt())
                .build();
    }

    public AdminFeedbackResponse toAdminResponse(EventFeedback feedback) {
        Registration registration = feedback.getRegistration();
        Event event = registration.getEvent();
        return AdminFeedbackResponse.builder()
                .id(feedback.getId())
                .eventId(event.getId())
                .eventTitle(event.getTitle())
                .registrationId(registration.getId())
                .userId(registration.getUserId())
                .overallRating(feedback.getOverallRating())
                .organizationRating(feedback.getOrganizationRating())
                .activitiesRating(feedback.getActivitiesRating())
                .venueRating(feedback.getVenueRating())
                .staffRating(feedback.getStaffRating())
                .comment(feedback.getComment())
                .sentiment(feedback.getSentiment())
                .sentimentScore(feedback.getSentimentScore())
                .sentimentMethod(feedback.getSentimentMethod())
                .status(feedback.getStatus())
                .adminReply(feedback.getAdminReply())
                .repliedBy(feedback.getRepliedBy())
                .repliedAt(feedback.getRepliedAt())
                .moderationReason(feedback.getModerationReason())
                .moderatedBy(feedback.getModeratedBy())
                .moderatedAt(feedback.getModeratedAt())
                .createdAt(feedback.getCreatedAt())
                .updatedAt(feedback.getUpdatedAt())
                .build();
    }
}
