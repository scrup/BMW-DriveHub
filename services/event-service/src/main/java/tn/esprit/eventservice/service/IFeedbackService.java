package tn.esprit.eventservice.service;

import tn.esprit.eventservice.dto.AdminFeedbackResponse;
import tn.esprit.eventservice.dto.FeedbackEligibilityResponse;
import tn.esprit.eventservice.dto.FeedbackModerationRequest;
import tn.esprit.eventservice.dto.FeedbackReplyRequest;
import tn.esprit.eventservice.dto.FeedbackRequest;
import tn.esprit.eventservice.dto.FeedbackResponse;
import tn.esprit.eventservice.dto.FeedbackSummaryResponse;
import tn.esprit.eventservice.dto.PageResponse;
import tn.esprit.eventservice.enums.FeedbackStatus;
import tn.esprit.eventservice.enums.SentimentType;

import java.time.LocalDate;
import java.util.UUID;

public interface IFeedbackService {

    FeedbackResponse submitFeedback(UUID eventId, FeedbackRequest request);

    FeedbackResponse getMyFeedbackForEvent(UUID eventId, String userId);

    FeedbackResponse updateMyFeedback(UUID eventId, FeedbackRequest request);

    void deleteMyFeedback(UUID eventId, String userId);

    FeedbackEligibilityResponse checkEligibility(UUID eventId, String userId);

    PageResponse<FeedbackResponse> getMyFeedbackHistory(String userId, int page, int pageSize);

    PageResponse<FeedbackResponse> getPublishedFeedback(
            UUID eventId,
            Integer rating,
            SentimentType sentiment,
            LocalDate fromDate,
            LocalDate toDate,
            int page,
            int pageSize
    );

    FeedbackSummaryResponse getPublicSummary(UUID eventId);

    PageResponse<AdminFeedbackResponse> getAdminFeedback(
            UUID eventId,
            Integer rating,
            SentimentType sentiment,
            FeedbackStatus status,
            LocalDate fromDate,
            LocalDate toDate,
            int page,
            int pageSize
    );

    AdminFeedbackResponse moderateFeedback(UUID feedbackId, FeedbackModerationRequest request);

    AdminFeedbackResponse replyToFeedback(UUID feedbackId, FeedbackReplyRequest request);

    FeedbackSummaryResponse getAdminSummary(UUID eventId);
}
