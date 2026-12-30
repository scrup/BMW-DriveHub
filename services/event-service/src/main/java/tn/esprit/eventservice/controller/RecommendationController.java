package tn.esprit.eventservice.controller;

import tn.esprit.eventservice.config.CurrentSubject;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tn.esprit.eventservice.dto.ErrorResponse;
import tn.esprit.eventservice.dto.RecommendationResponse;
import tn.esprit.eventservice.dto.UserPreferenceResponse;
import tn.esprit.eventservice.enums.EventCategory;
import tn.esprit.eventservice.service.IRecommendationService;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@Tag(name = "Event Recommendations", description = "Explainable Content-Based Filtering recommendations, similar events, and trending discovery")
public class RecommendationController {

    private final IRecommendationService recommendationService;

    @Operation(
            summary = "Get personalized event recommendations",
            description = "Returns explainable recommendations ranked deterministically by weighted affinity score (or cold-start popularity when no history exists)."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Recommendations returned"),
            @ApiResponse(responseCode = "400", description = "Invalid limit, date range, or userId",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @GetMapping("/events/recommendations")
    public ResponseEntity<List<RecommendationResponse>> getPersonalizedRecommendations(
            @Parameter(hidden = true) @CurrentSubject String userId,
            @RequestParam(defaultValue = "10") int limit,
            @RequestParam(required = false) EventCategory category,
            @RequestParam(required = false) String city,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate
    ) {
        return ResponseEntity.ok(
                recommendationService.getPersonalizedRecommendations(userId, limit, category, city, startDate, endDate)
        );
    }

    @Operation(
            summary = "Get similar upcoming events",
            description = "Returns upcoming events similar to the reference event based on category, BMW models, and city."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Similar events returned"),
            @ApiResponse(responseCode = "400", description = "Invalid limit",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Reference event not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @GetMapping("/events/{eventId}/similar")
    public ResponseEntity<List<RecommendationResponse>> getSimilarEvents(
            @PathVariable UUID eventId,
            @RequestParam(defaultValue = "5") int limit
    ) {
        return ResponseEntity.ok(recommendationService.getSimilarEvents(eventId, limit));
    }

    @Operation(
            summary = "Get my derived preference profile (CUSTOMER)",
            description = "Returns the dynamically computed preference profile for the current user."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Preference profile returned",
                    content = @Content(schema = @Schema(implementation = UserPreferenceResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid request parameters",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @GetMapping("/recommendations/preferences/me")
    public ResponseEntity<UserPreferenceResponse> getUserPreferences(
            @Parameter(hidden = true) @CurrentSubject String userId
    ) {
        return ResponseEntity.ok(recommendationService.getUserPreferences(userId));
    }

    @Operation(
            summary = "Get trending upcoming events",
            description = "Returns upcoming events ranked by recent favorites, recent confirmed registrations, and fill rate."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Trending events returned"),
            @ApiResponse(responseCode = "400", description = "Invalid limit",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @GetMapping("/events/trending")
    public ResponseEntity<List<RecommendationResponse>> getTrendingEvents(
            @RequestParam(defaultValue = "10") int limit
    ) {
        return ResponseEntity.ok(recommendationService.getTrendingEvents(limit));
    }
}
