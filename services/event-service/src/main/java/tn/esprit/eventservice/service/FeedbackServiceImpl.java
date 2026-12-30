package tn.esprit.eventservice.service;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.eventservice.dto.AdminFeedbackResponse;
import tn.esprit.eventservice.dto.FeedbackEligibilityResponse;
import tn.esprit.eventservice.dto.FeedbackModerationRequest;
import tn.esprit.eventservice.dto.FeedbackReplyRequest;
import tn.esprit.eventservice.dto.FeedbackRequest;
import tn.esprit.eventservice.dto.FeedbackResponse;
import tn.esprit.eventservice.dto.FeedbackSummaryResponse;
import tn.esprit.eventservice.dto.PageResponse;
import tn.esprit.eventservice.entity.Event;
import tn.esprit.eventservice.entity.EventFeedback;
import tn.esprit.eventservice.entity.Registration;
import tn.esprit.eventservice.entity.Ticket;
import tn.esprit.eventservice.enums.EventStatus;
import tn.esprit.eventservice.enums.FeedbackStatus;
import tn.esprit.eventservice.enums.ModerationAction;
import tn.esprit.eventservice.enums.NotificationType;
import tn.esprit.eventservice.enums.RegistrationStatus;
import tn.esprit.eventservice.enums.SentimentType;
import tn.esprit.eventservice.exception.BusinessException;
import tn.esprit.eventservice.exception.ConflictException;
import tn.esprit.eventservice.exception.ResourceNotFoundException;
import tn.esprit.eventservice.mapper.FeedbackMapper;
import tn.esprit.eventservice.repository.EventFeedbackRepository;
import tn.esprit.eventservice.repository.EventFeedbackSpecifications;
import tn.esprit.eventservice.repository.EventRepository;
import tn.esprit.eventservice.repository.RegistrationRepository;
import tn.esprit.eventservice.repository.TicketRepository;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class FeedbackServiceImpl implements IFeedbackService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_USER_ID_LENGTH = 64;
    private static final int MAX_COMMENT_LENGTH = 2000;
    private static final int MAX_REASON_LENGTH = 500;
    private static final Pattern TIME_RANGE_PATTERN =
            Pattern.compile("^([01]\\d|2[0-3]):([0-5]\\d)\\s*[–-]\\s*([01]\\d|2[0-3]):([0-5]\\d)$");
    private static final Sort DEFAULT_FEEDBACK_SORT =
            Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id"));

    private final EventRepository eventRepository;
    private final RegistrationRepository registrationRepository;
    private final TicketRepository ticketRepository;
    private final EventFeedbackRepository eventFeedbackRepository;
    private final ISentimentAnalyzer sentimentAnalyzer;
    private final FeedbackMapper feedbackMapper;
    private final ApplicationEventPublisher eventPublisher;

    @Value("${event.timezone:Africa/Tunis}")
    private String timezone = "Africa/Tunis";

    private Clock clock;

    @Override
    @Transactional
    public FeedbackResponse submitFeedback(UUID eventId, FeedbackRequest request) {
        if (request == null) {
            throw new BusinessException("INVALID_REQUEST", "Feedback request body is required.");
        }
        String normalizedUserId = normalizeActor(request.getUserId(), "User identifier is required.");
        validateRatings(request);

        Event event = eventRepository.findByIdForUpdate(eventId)
                .orElseThrow(() -> eventNotFound(eventId));

        ZonedDateTime now = currentDateTime();
        Registration registration = validateEligibilityForMutation(event, normalizedUserId, now);

        String normalizedComment = normalizeComment(request.getComment());
        ISentimentAnalyzer.SentimentResult sentiment = sentimentAnalyzer.analyze(normalizedComment);

        Optional<EventFeedback> existingOpt = eventFeedbackRepository.findByRegistrationId(registration.getId());
        EventFeedback feedback;
        if (existingOpt.isPresent()) {
            feedback = existingOpt.get();
            if (feedback.getStatus() == FeedbackStatus.PUBLISHED) {
                throw new ConflictException(
                        "FEEDBACK_ALREADY_EXISTS",
                        "You have already submitted feedback for this event."
                );
            }
            if (feedback.getStatus() == FeedbackStatus.HIDDEN) {
                throw new ConflictException(
                        "FEEDBACK_MODERATED",
                        "Your feedback was hidden by moderation and cannot be republished."
                );
            }
            // Reuse the logically deleted row if eligible.
            applyRatingsAndComment(feedback, request, normalizedComment, sentiment);
            feedback.setStatus(FeedbackStatus.PUBLISHED);
        } else {
            feedback = EventFeedback.builder()
                    .registration(registration)
                    .overallRating(request.getOverallRating())
                    .organizationRating(request.getOrganizationRating())
                    .activitiesRating(request.getActivitiesRating())
                    .venueRating(request.getVenueRating())
                    .staffRating(request.getStaffRating())
                    .comment(normalizedComment)
                    .sentiment(sentiment.sentiment())
                    .sentimentScore(sentiment.score())
                    .sentimentMethod(sentiment.method())
                    .status(FeedbackStatus.PUBLISHED)
                    .build();
        }

        EventFeedback saved = eventFeedbackRepository.saveAndFlush(feedback);
        return feedbackMapper.toPublicResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public FeedbackResponse getMyFeedbackForEvent(UUID eventId, String userId) {
        if (!eventRepository.existsById(eventId)) {
            throw eventNotFound(eventId);
        }
        String normalizedUserId = normalizeActor(userId, "User identifier is required.");
        EventFeedback feedback = eventFeedbackRepository.findByEventIdAndUserId(eventId, normalizedUserId)
                .filter(f -> f.getStatus() != FeedbackStatus.DELETED)
                .orElseThrow(() -> feedbackNotFoundForUser(eventId));
        return feedbackMapper.toPublicResponse(feedback);
    }

    @Override
    @Transactional
    public FeedbackResponse updateMyFeedback(UUID eventId, FeedbackRequest request) {
        if (request == null) {
            throw new BusinessException("INVALID_REQUEST", "Feedback request body is required.");
        }
        String normalizedUserId = normalizeActor(request.getUserId(), "User identifier is required.");
        validateRatings(request);

        Event event = eventRepository.findByIdForUpdate(eventId)
                .orElseThrow(() -> eventNotFound(eventId));

        ZonedDateTime now = currentDateTime();
        Registration registration = validateEligibilityForMutation(event, normalizedUserId, now);

        EventFeedback feedback = eventFeedbackRepository.findByRegistrationId(registration.getId())
                .orElseThrow(() -> feedbackNotFoundForUser(eventId));

        if (feedback.getStatus() == FeedbackStatus.DELETED) {
            throw new ConflictException(
                    "FEEDBACK_DELETED",
                    "Deleted feedback cannot be updated directly; submit feedback again to republish."
            );
        }
        if (feedback.getStatus() == FeedbackStatus.HIDDEN) {
            throw new ConflictException(
                    "FEEDBACK_MODERATED",
                    "A feedback hidden by moderation cannot be modified or republished."
            );
        }

        String normalizedComment = normalizeComment(request.getComment());
        ISentimentAnalyzer.SentimentResult sentiment = sentimentAnalyzer.analyze(normalizedComment);
        applyRatingsAndComment(feedback, request, normalizedComment, sentiment);

        EventFeedback saved = eventFeedbackRepository.saveAndFlush(feedback);
        return feedbackMapper.toPublicResponse(saved);
    }

    @Override
    @Transactional
    public void deleteMyFeedback(UUID eventId, String userId) {
        String normalizedUserId = normalizeActor(userId, "User identifier is required.");
        if (!eventRepository.existsById(eventId)) {
            throw eventNotFound(eventId);
        }
        eventRepository.findByIdForUpdate(eventId);

        Registration registration = registrationRepository.findByEventIdAndUserId(eventId, normalizedUserId)
                .orElseThrow(() -> feedbackNotFoundForUser(eventId));

        EventFeedback feedback = eventFeedbackRepository.findByRegistrationId(registration.getId())
                .orElseThrow(() -> feedbackNotFoundForUser(eventId));

        if (feedback.getStatus() == FeedbackStatus.DELETED) {
            throw new ConflictException("FEEDBACK_ALREADY_DELETED", "This feedback has already been deleted.");
        }
        if (feedback.getStatus() == FeedbackStatus.HIDDEN) {
            throw new ConflictException(
                    "FEEDBACK_MODERATED",
                    "A feedback hidden by moderation cannot be deleted or republished."
            );
        }

        feedback.setStatus(FeedbackStatus.DELETED);
        eventFeedbackRepository.saveAndFlush(feedback);
    }

    @Override
    @Transactional(readOnly = true)
    public FeedbackEligibilityResponse checkEligibility(UUID eventId, String userId) {
        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> eventNotFound(eventId));
        String normalizedUserId = normalizeActor(userId, "User identifier is required.");

        if (event.getStatus() == EventStatus.CANCELLED) {
            return FeedbackEligibilityResponse.builder()
                    .eligible(false)
                    .reasonCode("EVENT_CANCELLED")
                    .message("Feedback cannot be submitted for a cancelled event.")
                    .build();
        }
        if (event.getStatus() == EventStatus.POSTPONED) {
            return FeedbackEligibilityResponse.builder()
                    .eligible(false)
                    .reasonCode("EVENT_POSTPONED")
                    .message("Feedback cannot be submitted for a postponed event.")
                    .build();
        }

        ZonedDateTime now = currentDateTime();
        if (!isEffectivelyCompleted(event, now)) {
            return FeedbackEligibilityResponse.builder()
                    .eligible(false)
                    .reasonCode("EVENT_NOT_COMPLETED")
                    .message("Feedback is only open after the event has completed.")
                    .build();
        }

        Optional<Registration> regOpt = registrationRepository.findByEventIdAndUserId(eventId, normalizedUserId);
        if (regOpt.isEmpty() || regOpt.get().getStatus() != RegistrationStatus.CONFIRMED) {
            return FeedbackEligibilityResponse.builder()
                    .eligible(false)
                    .reasonCode("REGISTRATION_REQUIRED")
                    .message("Only participants with a confirmed registration can submit feedback.")
                    .build();
        }

        Registration reg = regOpt.get();
        boolean checkedIn = ticketRepository.findByRegistrationId(reg.getId())
                .map(ticket -> Boolean.TRUE.equals(ticket.getUsed()))
                .orElse(false);
        if (!checkedIn) {
            return FeedbackEligibilityResponse.builder()
                    .eligible(false)
                    .reasonCode("CHECK_IN_REQUIRED")
                    .message("Only participants who checked in to the event can submit feedback.")
                    .build();
        }

        Optional<EventFeedback> existingOpt = eventFeedbackRepository.findByRegistrationId(reg.getId());
        if (existingOpt.isPresent()) {
            EventFeedback existing = existingOpt.get();
            if (existing.getStatus() == FeedbackStatus.PUBLISHED) {
                return FeedbackEligibilityResponse.builder()
                        .eligible(false)
                        .reasonCode("FEEDBACK_ALREADY_EXISTS")
                        .message("You have already submitted feedback for this event.")
                        .existingFeedbackId(existing.getId())
                        .existingFeedbackStatus(existing.getStatus())
                        .build();
            }
            if (existing.getStatus() == FeedbackStatus.HIDDEN) {
                return FeedbackEligibilityResponse.builder()
                        .eligible(false)
                        .reasonCode("FEEDBACK_MODERATED")
                        .message("Your feedback was hidden by moderation and cannot be republished.")
                        .existingFeedbackId(existing.getId())
                        .existingFeedbackStatus(existing.getStatus())
                        .build();
            }
            return FeedbackEligibilityResponse.builder()
                    .eligible(true)
                    .reasonCode("ELIGIBLE_TO_REPUBLISH")
                    .message("You are eligible to republish your feedback for this event.")
                    .existingFeedbackId(existing.getId())
                    .existingFeedbackStatus(existing.getStatus())
                    .build();
        }

        return FeedbackEligibilityResponse.builder()
                .eligible(true)
                .reasonCode("ELIGIBLE")
                .message("You are eligible to submit feedback for this event.")
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<FeedbackResponse> getMyFeedbackHistory(String userId, int page, int pageSize) {
        String normalizedUserId = normalizeActor(userId, "User identifier is required.");
        Pageable pageable = buildPageable(page, pageSize);
        Page<EventFeedback> springPage = eventFeedbackRepository.findByRegistrationUserIdAndStatusNot(
                normalizedUserId,
                FeedbackStatus.DELETED,
                pageable
        );
        List<FeedbackResponse> items = springPage.getContent().stream()
                .map(feedbackMapper::toPublicResponse)
                .toList();
        return PageResponse.from(springPage, items);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<FeedbackResponse> getPublishedFeedback(
            UUID eventId,
            Integer rating,
            SentimentType sentiment,
            LocalDate fromDate,
            LocalDate toDate,
            int page,
            int pageSize
    ) {
        if (!eventRepository.existsById(eventId)) {
            throw eventNotFound(eventId);
        }
        validateDateAndRatingFilters(rating, fromDate, toDate);
        Pageable pageable = buildPageable(page, pageSize);

        Page<EventFeedback> springPage = eventFeedbackRepository.findAll(
                EventFeedbackSpecifications.withFilters(
                        eventId,
                        rating,
                        sentiment,
                        FeedbackStatus.PUBLISHED,
                        toStartOfDayInstant(fromDate),
                        toEndOfDayInstant(toDate)
                ),
                pageable
        );
        List<FeedbackResponse> items = springPage.getContent().stream()
                .map(feedbackMapper::toPublicResponse)
                .toList();
        return PageResponse.from(springPage, items);
    }

    @Override
    @Transactional(readOnly = true)
    public FeedbackSummaryResponse getPublicSummary(UUID eventId) {
        if (!eventRepository.existsById(eventId)) {
            throw eventNotFound(eventId);
        }
        return buildSummary(eventId, false);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<AdminFeedbackResponse> getAdminFeedback(
            UUID eventId,
            Integer rating,
            SentimentType sentiment,
            FeedbackStatus status,
            LocalDate fromDate,
            LocalDate toDate,
            int page,
            int pageSize
    ) {
        if (!eventRepository.existsById(eventId)) {
            throw eventNotFound(eventId);
        }
        validateDateAndRatingFilters(rating, fromDate, toDate);
        Pageable pageable = buildPageable(page, pageSize);

        Page<EventFeedback> springPage = eventFeedbackRepository.findAll(
                EventFeedbackSpecifications.withFilters(
                        eventId,
                        rating,
                        sentiment,
                        status,
                        toStartOfDayInstant(fromDate),
                        toEndOfDayInstant(toDate)
                ),
                pageable
        );
        List<AdminFeedbackResponse> items = springPage.getContent().stream()
                .map(feedbackMapper::toAdminResponse)
                .toList();
        return PageResponse.from(springPage, items);
    }

    @Override
    @Transactional
    public AdminFeedbackResponse moderateFeedback(UUID feedbackId, FeedbackModerationRequest request) {
        if (request == null || request.getAction() == null) {
            throw new BusinessException("INVALID_REQUEST", "Moderation action is required.");
        }
        String adminId = normalizeActor(request.getAdminId(), "Admin identifier (adminId) is required.");

        EventFeedback feedback = eventFeedbackRepository.findByIdWithRegistrationAndEvent(feedbackId)
                .orElseThrow(() -> feedbackNotFound(feedbackId));

        if (feedback.getStatus() == FeedbackStatus.DELETED) {
            throw new ConflictException("FEEDBACK_DELETED", "Deleted feedback cannot be moderated.");
        }

        Instant now = currentDateTime().toInstant();
        if (request.getAction() == ModerationAction.HIDE) {
            if (feedback.getStatus() == FeedbackStatus.HIDDEN) {
                throw new ConflictException("FEEDBACK_ALREADY_HIDDEN", "This feedback is already hidden.");
            }
            String reason = normalizeModerationReason(request.getReason());
            feedback.setStatus(FeedbackStatus.HIDDEN);
            feedback.setModerationReason(reason);
            feedback.setModeratedBy(adminId);
            feedback.setModeratedAt(now);
        } else if (request.getAction() == ModerationAction.RESTORE) {
            if (feedback.getStatus() != FeedbackStatus.HIDDEN) {
                throw new ConflictException("FEEDBACK_NOT_HIDDEN", "Only hidden feedback can be restored.");
            }
            feedback.setStatus(FeedbackStatus.PUBLISHED);
            feedback.setModeratedBy(adminId);
            feedback.setModeratedAt(now);
            if (request.getReason() != null && !request.getReason().isBlank()) {
                feedback.setModerationReason(normalizeModerationReason(request.getReason()));
            }
        }

        EventFeedback saved = eventFeedbackRepository.saveAndFlush(feedback);
        eventPublisher.publishEvent(new NotificationCommand(
                saved.getRegistration().getUserId(),
                saved.getRegistration().getEvent().getId(),
                NotificationType.FEEDBACK_ADMIN_REPLY,
                "Official reply to your feedback",
                "An administrator replied to your feedback on " + saved.getRegistration().getEvent().getTitle() + ".",
                "/events/" + saved.getRegistration().getEvent().getId() + "/feedback",
                "FB_REPLY:" + saved.getId() + ":" + saved.getRepliedAt().toEpochMilli()
        ));
        return feedbackMapper.toAdminResponse(saved);
    }

    @Override
    @Transactional
    public AdminFeedbackResponse replyToFeedback(UUID feedbackId, FeedbackReplyRequest request) {
        if (request == null) {
            throw new BusinessException("INVALID_REQUEST", "Reply request body is required.");
        }
        String adminId = normalizeActor(request.getAdminId(), "Admin identifier (adminId) is required.");
        if (request.getReply() == null || request.getReply().isBlank()) {
            throw new BusinessException("INVALID_REPLY", "Reply text is required.");
        }
        String reply = request.getReply().trim();
        if (reply.length() < 2 || reply.length() > MAX_COMMENT_LENGTH) {
            throw new BusinessException(
                    "INVALID_REPLY",
                    "Reply must be between 2 and " + MAX_COMMENT_LENGTH + " characters."
            );
        }

        EventFeedback feedback = eventFeedbackRepository.findByIdWithRegistrationAndEvent(feedbackId)
                .orElseThrow(() -> feedbackNotFound(feedbackId));

        if (feedback.getStatus() == FeedbackStatus.DELETED) {
            throw new ConflictException("FEEDBACK_DELETED", "Cannot reply to a deleted feedback.");
        }

        // Only update official reply fields; never alter participant ratings or comment.
        feedback.setAdminReply(reply);
        feedback.setRepliedBy(adminId);
        feedback.setRepliedAt(currentDateTime().toInstant());

        EventFeedback saved = eventFeedbackRepository.saveAndFlush(feedback);
        eventPublisher.publishEvent(new NotificationCommand(
                saved.getRegistration().getUserId(),
                saved.getRegistration().getEvent().getId(),
                NotificationType.FEEDBACK_ADMIN_REPLY,
                "Official reply to your feedback",
                "An administrator replied to your feedback on " + saved.getRegistration().getEvent().getTitle() + ".",
                "/events/" + saved.getRegistration().getEvent().getId() + "/feedback",
                "FB_REPLY:" + saved.getId() + ":" + saved.getRepliedAt().toEpochMilli()
        ));
        return feedbackMapper.toAdminResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public FeedbackSummaryResponse getAdminSummary(UUID eventId) {
        if (!eventRepository.existsById(eventId)) {
            throw eventNotFound(eventId);
        }
        return buildSummary(eventId, true);
    }

    private FeedbackSummaryResponse buildSummary(UUID eventId, boolean includeModerationCounts) {
        Object[] aggRow = eventFeedbackRepository.aggregateSummaryByEventIdAndStatus(eventId, FeedbackStatus.PUBLISHED);
        // Hibernate wraps multi-column aggregate in an Object[] (sometimes nested in Object[] when 1 row).
        Object[] stats = (aggRow != null && aggRow.length == 1 && aggRow[0] instanceof Object[] nested)
                ? nested
                : aggRow;

        long publishedCount = stats != null && stats[0] != null ? ((Number) stats[0]).longValue() : 0L;
        double avgOverall = publishedCount > 0 && stats[1] != null ? round2(((Number) stats[1]).doubleValue()) : 0.0;
        double avgOrg = publishedCount > 0 && stats[2] != null ? round2(((Number) stats[2]).doubleValue()) : 0.0;
        double avgActivities = publishedCount > 0 && stats[3] != null ? round2(((Number) stats[3]).doubleValue()) : 0.0;
        double avgVenue = publishedCount > 0 && stats[4] != null ? round2(((Number) stats[4]).doubleValue()) : 0.0;
        double avgStaff = publishedCount > 0 && stats[5] != null ? round2(((Number) stats[5]).doubleValue()) : 0.0;
        long commentCount = stats != null && stats[6] != null ? ((Number) stats[6]).longValue() : 0L;

        Map<Integer, Long> ratingDistribution = new LinkedHashMap<>();
        for (int star = 1; star <= 5; star++) {
            ratingDistribution.put(star, 0L);
        }
        for (Object[] row : eventFeedbackRepository.countRatingDistributionByEventIdAndStatus(
                eventId, FeedbackStatus.PUBLISHED)) {
            Integer star = ((Number) row[0]).intValue();
            Long count = ((Number) row[1]).longValue();
            ratingDistribution.put(star, count);
        }

        Map<SentimentType, Long> sentimentCounts = new EnumMap<>(SentimentType.class);
        Map<SentimentType, Double> sentimentPercentages = new EnumMap<>(SentimentType.class);
        for (SentimentType type : SentimentType.values()) {
            sentimentCounts.put(type, 0L);
            sentimentPercentages.put(type, 0.0);
        }
        for (Object[] row : eventFeedbackRepository.countSentimentsByEventIdAndStatus(
                eventId, FeedbackStatus.PUBLISHED)) {
            SentimentType type = (SentimentType) row[0];
            long count = ((Number) row[1]).longValue();
            sentimentCounts.put(type, count);
            if (publishedCount > 0) {
                sentimentPercentages.put(type, round2((count * 100.0) / publishedCount));
            }
        }

        long checkedInCount = ticketRepository.countByRegistrationEventIdAndUsedTrue(eventId);
        double responseRate = checkedInCount > 0 ? round2((publishedCount * 100.0) / checkedInCount) : 0.0;

        Long hiddenCount = includeModerationCounts
                ? eventFeedbackRepository.countByRegistrationEventIdAndStatus(eventId, FeedbackStatus.HIDDEN)
                : null;
        Long deletedCount = includeModerationCounts
                ? eventFeedbackRepository.countByRegistrationEventIdAndStatus(eventId, FeedbackStatus.DELETED)
                : null;

        return FeedbackSummaryResponse.builder()
                .eventId(eventId)
                .publishedCount(publishedCount)
                .averageOverallRating(avgOverall)
                .averageOrganizationRating(avgOrg)
                .averageActivitiesRating(avgActivities)
                .averageVenueRating(avgVenue)
                .averageStaffRating(avgStaff)
                .ratingDistribution(ratingDistribution)
                .checkedInCount(checkedInCount)
                .responseRate(responseRate)
                .sentimentCounts(sentimentCounts)
                .sentimentPercentages(sentimentPercentages)
                .commentCount(commentCount)
                .hiddenCount(hiddenCount)
                .deletedCount(deletedCount)
                .build();
    }

    private Registration validateEligibilityForMutation(Event event, String userId, ZonedDateTime now) {
        if (event.getStatus() == EventStatus.CANCELLED) {
            throw new ConflictException("EVENT_CANCELLED", "Feedback cannot be submitted for a cancelled event.");
        }
        if (event.getStatus() == EventStatus.POSTPONED) {
            throw new ConflictException("EVENT_POSTPONED", "Feedback cannot be submitted for a postponed event.");
        }
        if (!isEffectivelyCompleted(event, now)) {
            throw new ConflictException("EVENT_NOT_COMPLETED", "Feedback is only allowed after the event completes.");
        }

        Registration registration = registrationRepository.findByEventIdAndUserId(event.getId(), userId)
                .filter(reg -> reg.getStatus() == RegistrationStatus.CONFIRMED)
                .orElseThrow(() -> new ConflictException(
                        "REGISTRATION_REQUIRED",
                        "Only participants with a confirmed registration can submit feedback."
                ));

        Ticket ticket = ticketRepository.findByRegistrationId(registration.getId())
                .orElseThrow(() -> new ConflictException(
                        "CHECK_IN_REQUIRED",
                        "Only participants who checked in to the event can submit feedback."
                ));
        if (!Boolean.TRUE.equals(ticket.getUsed())) {
            throw new ConflictException(
                    "CHECK_IN_REQUIRED",
                    "Only participants who checked in to the event can submit feedback."
            );
        }

        return registration;
    }

    private void applyRatingsAndComment(
            EventFeedback feedback,
            FeedbackRequest request,
            String normalizedComment,
            ISentimentAnalyzer.SentimentResult sentiment
    ) {
        feedback.setOverallRating(request.getOverallRating());
        feedback.setOrganizationRating(request.getOrganizationRating());
        feedback.setActivitiesRating(request.getActivitiesRating());
        feedback.setVenueRating(request.getVenueRating());
        feedback.setStaffRating(request.getStaffRating());
        feedback.setComment(normalizedComment);
        feedback.setSentiment(sentiment.sentiment());
        feedback.setSentimentScore(sentiment.score());
        feedback.setSentimentMethod(sentiment.method());
    }

    private void validateRatings(FeedbackRequest request) {
        validateRatingValue(request.getOverallRating(), "overallRating");
        validateRatingValue(request.getOrganizationRating(), "organizationRating");
        validateRatingValue(request.getActivitiesRating(), "activitiesRating");
        validateRatingValue(request.getVenueRating(), "venueRating");
        validateRatingValue(request.getStaffRating(), "staffRating");
    }

    private void validateRatingValue(Integer value, String field) {
        if (value == null || value < 1 || value > 5) {
            throw new BusinessException("INVALID_RATING", field + " must be between 1 and 5.");
        }
    }

    private void validateDateAndRatingFilters(Integer rating, LocalDate fromDate, LocalDate toDate) {
        if (rating != null && (rating < 1 || rating > 5)) {
            throw new BusinessException("INVALID_RATING", "Rating filter must be between 1 and 5.");
        }
        if (fromDate != null && toDate != null && fromDate.isAfter(toDate)) {
            throw new BusinessException("INVALID_DATE_RANGE", "fromDate must be on or before toDate.");
        }
    }

    private Pageable buildPageable(int page, int pageSize) {
        if (page < 1) {
            throw new BusinessException("INVALID_PAGINATION", "Page number must be greater than or equal to 1.");
        }
        if (pageSize < 1 || pageSize > MAX_PAGE_SIZE) {
            throw new BusinessException(
                    "INVALID_PAGINATION",
                    "Page size must be between 1 and " + MAX_PAGE_SIZE + "."
            );
        }
        return PageRequest.of(page - 1, pageSize, DEFAULT_FEEDBACK_SORT);
    }

    private boolean isEffectivelyCompleted(Event event, ZonedDateTime now) {
        if (event.getStatus() == EventStatus.COMPLETED) {
            return true;
        }
        if (event.getStatus() == EventStatus.CANCELLED || event.getStatus() == EventStatus.POSTPONED) {
            return false;
        }
        LocalDate today = now.toLocalDate();
        if (event.getDate().isBefore(today)) {
            return true;
        }
        if (event.getDate().isEqual(today)) {
            LocalTime endTime = parseEndTime(event.getTimeRange());
            return !now.toLocalTime().isBefore(endTime);
        }
        return false;
    }

    private LocalTime parseEndTime(String raw) {
        Matcher matcher = TIME_RANGE_PATTERN.matcher(raw.trim());
        if (!matcher.matches()) {
            throw new BusinessException("INVALID_TIME_RANGE", "Invalid event time range: " + raw);
        }
        return LocalTime.of(Integer.parseInt(matcher.group(3)), Integer.parseInt(matcher.group(4)));
    }

    private String normalizeComment(String comment) {
        if (comment == null || comment.isBlank()) {
            return null;
        }
        String trimmed = comment.trim();
        if (trimmed.length() > MAX_COMMENT_LENGTH) {
            throw new BusinessException(
                    "INVALID_COMMENT",
                    "Comment must not exceed " + MAX_COMMENT_LENGTH + " characters."
            );
        }
        return trimmed;
    }

    private String normalizeModerationReason(String reason) {
        if (reason == null || reason.isBlank()) {
            throw new BusinessException("INVALID_REASON", "A moderation reason is required when hiding feedback.");
        }
        String trimmed = reason.trim();
        if (trimmed.length() < 5 || trimmed.length() > MAX_REASON_LENGTH) {
            throw new BusinessException(
                    "INVALID_REASON",
                    "Moderation reason must be between 5 and " + MAX_REASON_LENGTH + " characters."
            );
        }
        return trimmed;
    }

    private String normalizeActor(String actor, String missingMessage) {
        if (actor == null || actor.isBlank()) {
            throw new BusinessException("INVALID_USER_ID", missingMessage);
        }
        String trimmed = actor.trim();
        if (trimmed.length() > MAX_USER_ID_LENGTH) {
            throw new BusinessException(
                    "INVALID_USER_ID",
                    "Identifier must not exceed " + MAX_USER_ID_LENGTH + " characters."
            );
        }
        return trimmed;
    }

    private Instant toStartOfDayInstant(LocalDate date) {
        return date == null ? null : date.atStartOfDay(ZoneId.of(timezone)).toInstant();
    }

    private Instant toEndOfDayInstant(LocalDate date) {
        return date == null ? null : date.plusDays(1).atStartOfDay(ZoneId.of(timezone)).toInstant().minusNanos(1);
    }

    private double round2(double value) {
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            return 0.0;
        }
        return Math.round(value * 100.0) / 100.0;
    }

    private ZonedDateTime currentDateTime() {
        ZoneId zoneId = ZoneId.of(timezone);
        return clock != null ? ZonedDateTime.now(clock).withZoneSameInstant(zoneId) : ZonedDateTime.now(zoneId);
    }

    void setClock(Clock clock) {
        this.clock = clock;
    }

    private ResourceNotFoundException eventNotFound(UUID eventId) {
        return new ResourceNotFoundException("EVENT_NOT_FOUND", "Event not found with id: " + eventId);
    }

    private ResourceNotFoundException feedbackNotFound(UUID feedbackId) {
        return new ResourceNotFoundException("FEEDBACK_NOT_FOUND", "Feedback not found with id: " + feedbackId);
    }

    private ResourceNotFoundException feedbackNotFoundForUser(UUID eventId) {
        return new ResourceNotFoundException(
                "FEEDBACK_NOT_FOUND",
                "No feedback found for this user on event: " + eventId
        );
    }
}
