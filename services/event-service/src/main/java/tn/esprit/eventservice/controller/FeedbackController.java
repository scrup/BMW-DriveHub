package tn.esprit.eventservice.controller;

import tn.esprit.eventservice.config.CurrentSubject;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tn.esprit.eventservice.dto.AdminFeedbackResponse;
import tn.esprit.eventservice.dto.ErrorResponse;
import tn.esprit.eventservice.dto.FeedbackEligibilityResponse;
import tn.esprit.eventservice.dto.FeedbackModerationRequest;
import tn.esprit.eventservice.dto.FeedbackReplyRequest;
import tn.esprit.eventservice.dto.FeedbackRequest;
import tn.esprit.eventservice.dto.FeedbackResponse;
import tn.esprit.eventservice.dto.FeedbackSummaryResponse;
import tn.esprit.eventservice.dto.PageResponse;
import tn.esprit.eventservice.enums.FeedbackStatus;
import tn.esprit.eventservice.enums.SentimentType;
import tn.esprit.eventservice.service.IFeedbackService;

import java.time.LocalDate;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@Tag(name = "Event Feedback & Ratings", description = "Participant feedback, satisfaction analytics, sentiment analysis, and moderation endpoints")
public class FeedbackController {

    private final IFeedbackService feedbackService;

    @Operation(
            summary = "Submit event feedback (CUSTOMER)",
            description = "Submits ratings and optional comment for a completed event after check-in."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Feedback submitted",
                    content = @Content(schema = @Schema(implementation = FeedbackResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid ratings or payload",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Event not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Ineligible, duplicate, or moderated feedback",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PostMapping("/events/{eventId}/feedback")
    public ResponseEntity<FeedbackResponse> submitFeedback(
            @PathVariable UUID eventId,
            @Valid @RequestBody FeedbackRequest request,
            @Parameter(hidden = true) @CurrentSubject String userId
    ) {
        request.setUserId(userId);
        return ResponseEntity.status(HttpStatus.CREATED).body(feedbackService.submitFeedback(eventId, request));
    }

    @Operation(
            summary = "Get my feedback for an event (CUSTOMER)",
            description = "Returns the current participant's non-deleted feedback for an event."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Feedback returned",
                    content = @Content(schema = @Schema(implementation = FeedbackResponse.class))),
            @ApiResponse(responseCode = "404", description = "Event or feedback not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @GetMapping("/events/{eventId}/feedback/me")
    public ResponseEntity<FeedbackResponse> getMyFeedbackForEvent(
            @PathVariable UUID eventId,
            @Parameter(hidden = true) @CurrentSubject String userId
    ) {
        return ResponseEntity.ok(feedbackService.getMyFeedbackForEvent(eventId, userId));
    }

    @Operation(
            summary = "Update my feedback for an event (CUSTOMER)",
            description = "Updates ratings/comment and recalculates sentiment. Refused if hidden by moderation."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Feedback updated",
                    content = @Content(schema = @Schema(implementation = FeedbackResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid ratings or payload",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Event or feedback not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Hidden by moderation or ineligible",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PutMapping("/events/{eventId}/feedback/me")
    public ResponseEntity<FeedbackResponse> updateMyFeedback(
            @PathVariable UUID eventId,
            @Valid @RequestBody FeedbackRequest request,
            @Parameter(hidden = true) @CurrentSubject String userId
    ) {
        request.setUserId(userId);
        return ResponseEntity.ok(feedbackService.updateMyFeedback(eventId, request));
    }

    @Operation(
            summary = "Delete my feedback for an event (CUSTOMER)",
            description = "Logically deletes the participant's feedback (status=DELETED)."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Feedback deleted"),
            @ApiResponse(responseCode = "404", description = "Event or feedback not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Already deleted or hidden by moderation",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @DeleteMapping("/events/{eventId}/feedback/me")
    public ResponseEntity<Void> deleteMyFeedback(
            @PathVariable UUID eventId,
            @Parameter(hidden = true) @CurrentSubject String userId
    ) {
        feedbackService.deleteMyFeedback(eventId, userId);
        return ResponseEntity.noContent().build();
    }

    @Operation(
            summary = "Check feedback eligibility (CUSTOMER)",
            description = "Checks whether the user can submit feedback for the event."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Eligibility evaluated",
                    content = @Content(schema = @Schema(implementation = FeedbackEligibilityResponse.class))),
            @ApiResponse(responseCode = "404", description = "Event not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @GetMapping("/events/{eventId}/feedback/eligibility")
    public ResponseEntity<FeedbackEligibilityResponse> checkEligibility(
            @PathVariable UUID eventId,
            @Parameter(hidden = true) @CurrentSubject String userId
    ) {
        return ResponseEntity.ok(feedbackService.checkEligibility(eventId, userId));
    }

    @Operation(
            summary = "Get all my submitted feedback (CUSTOMER)",
            description = "Returns paginated non-deleted feedback submitted by the participant across events."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Feedback history returned"),
            @ApiResponse(responseCode = "400", description = "Invalid pagination",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @GetMapping("/feedback/me")
    public ResponseEntity<PageResponse<FeedbackResponse>> getMyFeedbackHistory(
            @Parameter(hidden = true) @CurrentSubject String userId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize
    ) {
        return ResponseEntity.ok(feedbackService.getMyFeedbackHistory(userId, page, pageSize));
    }

    @Operation(
            summary = "List published feedback for an event",
            description = "Returns paginated PUBLISHED feedback without exposing private user/registration/ticket identifiers."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Published feedback returned"),
            @ApiResponse(responseCode = "400", description = "Invalid filter or pagination parameters",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Event not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @GetMapping("/events/{eventId}/feedback")
    public ResponseEntity<PageResponse<FeedbackResponse>> getPublishedFeedback(
            @PathVariable UUID eventId,
            @RequestParam(required = false) Integer rating,
            @RequestParam(required = false) SentimentType sentiment,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize
    ) {
        return ResponseEntity.ok(
                feedbackService.getPublishedFeedback(eventId, rating, sentiment, fromDate, toDate, page, pageSize)
        );
    }

    @Operation(
            summary = "Get public satisfaction summary for an event",
            description = "Returns satisfaction averages, rating distribution, response rate, and sentiment breakdown for PUBLISHED feedback."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Summary returned",
                    content = @Content(schema = @Schema(implementation = FeedbackSummaryResponse.class))),
            @ApiResponse(responseCode = "404", description = "Event not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @GetMapping("/events/{eventId}/feedback/summary")
    public ResponseEntity<FeedbackSummaryResponse> getPublicSummary(@PathVariable UUID eventId) {
        return ResponseEntity.ok(feedbackService.getPublicSummary(eventId));
    }

    @Operation(
            summary = "List all event feedback for moderation (ADMIN)",
            description = "Returns paginated feedback across statuses with optional rating, sentiment, status, and date filters."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Admin feedback list returned"),
            @ApiResponse(responseCode = "400", description = "Invalid filter or pagination parameters",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Event not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @GetMapping("/events/{eventId}/feedback/admin")
    public ResponseEntity<PageResponse<AdminFeedbackResponse>> getAdminFeedback(
            @PathVariable UUID eventId,
            @RequestParam(required = false) Integer rating,
            @RequestParam(required = false) SentimentType sentiment,
            @RequestParam(required = false) FeedbackStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize
    ) {
        return ResponseEntity.ok(
                feedbackService.getAdminFeedback(eventId, rating, sentiment, status, fromDate, toDate, page, pageSize)
        );
    }

    @Operation(
            summary = "Moderate feedback (ADMIN)",
            description = "Hides a feedback (with mandatory reason) or restores a previously hidden feedback."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Moderation applied",
                    content = @Content(schema = @Schema(implementation = AdminFeedbackResponse.class))),
            @ApiResponse(responseCode = "400", description = "Missing reason or invalid payload",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Feedback not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Invalid moderation transition",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PatchMapping("/feedback/{feedbackId}/moderation")
    public ResponseEntity<AdminFeedbackResponse> moderateFeedback(
            @PathVariable UUID feedbackId,
            @Valid @RequestBody FeedbackModerationRequest request,
            @Parameter(hidden = true) @CurrentSubject String adminId
    ) {
        request.setAdminId(adminId);
        return ResponseEntity.ok(feedbackService.moderateFeedback(feedbackId, request));
    }

    @Operation(
            summary = "Reply to feedback (ADMIN)",
            description = "Publishes or updates an official administrative reply without altering participant ratings or comment."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Reply saved",
                    content = @Content(schema = @Schema(implementation = AdminFeedbackResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid reply payload",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Feedback not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Cannot reply to deleted feedback",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PutMapping("/feedback/{feedbackId}/reply")
    public ResponseEntity<AdminFeedbackResponse> replyToFeedback(
            @PathVariable UUID feedbackId,
            @Valid @RequestBody FeedbackReplyRequest request,
            @Parameter(hidden = true) @CurrentSubject String adminId
    ) {
        request.setAdminId(adminId);
        return ResponseEntity.ok(feedbackService.replyToFeedback(feedbackId, request));
    }

    @Operation(
            summary = "Get administrative satisfaction summary (ADMIN)",
            description = "Returns satisfaction metrics for PUBLISHED feedback plus hidden and deleted counts."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Admin summary returned",
                    content = @Content(schema = @Schema(implementation = FeedbackSummaryResponse.class))),
            @ApiResponse(responseCode = "404", description = "Event not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @GetMapping("/events/{eventId}/feedback/admin/summary")
    public ResponseEntity<FeedbackSummaryResponse> getAdminSummary(@PathVariable UUID eventId) {
        return ResponseEntity.ok(feedbackService.getAdminSummary(eventId));
    }
}
