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
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tn.esprit.eventservice.dto.ErrorResponse;
import tn.esprit.eventservice.dto.FavoriteCountResponse;
import tn.esprit.eventservice.dto.FavoriteResponse;
import tn.esprit.eventservice.dto.FavoriteStatusResponse;
import tn.esprit.eventservice.dto.PageResponse;
import tn.esprit.eventservice.enums.EventCategory;
import tn.esprit.eventservice.enums.EventStatus;
import tn.esprit.eventservice.exception.BusinessException;
import tn.esprit.eventservice.service.IFavoriteService;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
@Tag(
        name = "Favorites",
        description = "Personal favorite events management with idempotent add/remove, filtering, sorting, and popularity counts"
)
public class FavoriteController {


    private final IFavoriteService favoriteService;

    @PostMapping("/api/v1/events/{eventId}/favorites")
    @Operation(
            summary = "Add an event to favorites (idempotent)",
            description = "Allowed for UPCOMING, REGISTRATION_OPEN, FULL, and POSTPONED events without requiring registration. "
                    + "Rejects new favorites for CANCELLED or COMPLETED events. Returns 201 when created or 200 if already favorited."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Event added to favorites", content = @Content(schema = @Schema(implementation = FavoriteResponse.class))),
            @ApiResponse(responseCode = "200", description = "Event was already in favorites (idempotent)", content = @Content(schema = @Schema(implementation = FavoriteResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid UUID or request payload", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Event not found", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Event is CANCELLED or COMPLETED", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<FavoriteResponse> addFavorite(
            @Parameter(description = "Event UUID", required = true)
            @PathVariable UUID eventId,
            @Parameter(hidden = true) @CurrentSubject String userId
    ) {
        IFavoriteService.AddFavoriteResult result = favoriteService.addFavorite(eventId, userId);
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(result.response());
    }

    @DeleteMapping("/api/v1/events/{eventId}/favorites/me")
    @Operation(
            summary = "Remove an event from favorites (idempotent)",
            description = "Uses the authenticated participant."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Favorite removed (or already absent)"),
            @ApiResponse(responseCode = "400", description = "Invalid UUID or userId", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Event not found", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<Void> removeFavorite(
            @Parameter(description = "Event UUID", required = true)
            @PathVariable UUID eventId,
            @Parameter(hidden = true) @CurrentSubject String userId
    ) {
        favoriteService.removeFavorite(eventId, userId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/api/v1/favorites/me")
    @Operation(
            summary = "List current user's favorite events with search, filters, sorting, and 1-based pagination",
            description = "Preserves existing favorites even if an event becomes CANCELLED, POSTPONED, or COMPLETED. "
                    + "Supports sortBy=createdAt|createdAt_asc|createdAt_desc|eventDate|eventDate_asc|eventDate_desc."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Paginated list of favorite events"),
            @ApiResponse(responseCode = "400", description = "Invalid parameter or pagination", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<PageResponse<FavoriteResponse>> getMyFavorites(
            @Parameter(hidden = true) @CurrentSubject String userId,
            @Parameter(description = "Case-insensitive search on title, city, or location")
            @RequestParam(required = false) String search,
            @Parameter(description = "EventCategory value or 'ALL'")
            @RequestParam(required = false) String category,
            @Parameter(description = "EventStatus value or 'ALL'")
            @RequestParam(required = false) String status,
            @Parameter(description = "Sort order: createdAt, createdAt_asc, createdAt_desc, eventDate, eventDate_asc, eventDate_desc")
            @RequestParam(required = false, defaultValue = "createdAt") String sortBy,
            @Parameter(description = "1-based page number (default: 1)")
            @RequestParam(defaultValue = "1") int page,
            @Parameter(description = "Page size between 1 and 100 (default: 9)")
            @RequestParam(defaultValue = "9") int pageSize
    ) {
        EventCategory parsedCategory = parseCategoryFilter(category);
        EventStatus parsedStatus = parseStatusFilter(status);
        return ResponseEntity.ok(
                favoriteService.getMyFavorites(userId, search, parsedCategory, parsedStatus, sortBy, page, pageSize)
        );
    }

    @GetMapping("/api/v1/favorites/me/ids")
    @Operation(
            summary = "Get IDs of all events favorited by the current user",
            description = "Optimized endpoint allowing the frontend to display heart icons in bulk without querying each event individually."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "List of favorited event UUIDs"),
            @ApiResponse(responseCode = "400", description = "Invalid request parameters", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<List<UUID>> getMyFavoriteEventIds(
            @Parameter(hidden = true) @CurrentSubject String userId
    ) {
        return ResponseEntity.ok(favoriteService.getMyFavoriteEventIds(userId));
    }

    @GetMapping("/api/v1/events/{eventId}/favorites/me")
    @Operation(
            summary = "Check whether an event is in the current user's favorites",
            description = "Uses the authenticated participant."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Favorite status retrieved", content = @Content(schema = @Schema(implementation = FavoriteStatusResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid UUID or userId", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Event not found", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<FavoriteStatusResponse> getFavoriteStatus(
            @Parameter(description = "Event UUID", required = true)
            @PathVariable UUID eventId,
            @Parameter(hidden = true) @CurrentSubject String userId
    ) {
        return ResponseEntity.ok(favoriteService.getFavoriteStatus(eventId, userId));
    }

    @GetMapping("/api/v1/events/{eventId}/favorites/count")
    @Operation(
            summary = "Get total favorite count for an event",
            description = "Public count endpoint; never exposes user identifiers."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Favorite count retrieved", content = @Content(schema = @Schema(implementation = FavoriteCountResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid UUID", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Event not found", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<FavoriteCountResponse> getFavoriteCount(
            @Parameter(description = "Event UUID", required = true)
            @PathVariable UUID eventId
    ) {
        return ResponseEntity.ok(favoriteService.getFavoriteCount(eventId));
    }

    private EventCategory parseCategoryFilter(String rawCategory) {
        if (rawCategory == null || rawCategory.isBlank() || "ALL".equalsIgnoreCase(rawCategory.trim())) {
            return null;
        }
        try {
            return EventCategory.valueOf(rawCategory.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new BusinessException(
                    "INVALID_PARAMETER",
                    "Invalid value for parameter 'category'. Allowed values: ALL, EXHIBITION, OPEN_DAY, AUTOMOTIVE_MEETUP, TRACK_EXPERIENCE."
            );
        }
    }

    private EventStatus parseStatusFilter(String rawStatus) {
        if (rawStatus == null || rawStatus.isBlank() || "ALL".equalsIgnoreCase(rawStatus.trim())) {
            return null;
        }
        try {
            return EventStatus.valueOf(rawStatus.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new BusinessException(
                    "INVALID_PARAMETER",
                    "Invalid value for parameter 'status'. Allowed values: ALL, UPCOMING, REGISTRATION_OPEN, FULL, COMPLETED, CANCELLED, POSTPONED."
            );
        }
    }
}
