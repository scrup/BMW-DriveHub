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
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tn.esprit.eventservice.dto.ErrorResponse;
import tn.esprit.eventservice.dto.NotificationResponse;
import tn.esprit.eventservice.dto.PageResponse;
import tn.esprit.eventservice.dto.UnreadCountResponse;
import tn.esprit.eventservice.enums.NotificationType;
import tn.esprit.eventservice.service.INotificationService;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/notifications")
@RequiredArgsConstructor
@Tag(name = "Event Notifications", description = "In-app notifications for event updates, waiting list, sessions, reminders, and feedback")
public class NotificationController {

    private final INotificationService notificationService;

    @Operation(
            summary = "List my notifications (CUSTOMER)",
            description = "Returns paginated notifications for the current user, filtered by read status and type."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Notifications returned"),
            @ApiResponse(responseCode = "400", description = "Invalid pagination",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @GetMapping("/me")
    public ResponseEntity<PageResponse<NotificationResponse>> getMyNotifications(
            @Parameter(hidden = true) @CurrentSubject String userId,
            @RequestParam(required = false) Boolean read,
            @RequestParam(required = false) NotificationType type,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize
    ) {
        return ResponseEntity.ok(notificationService.getMyNotifications(userId, read, type, page, pageSize));
    }

    @Operation(summary = "Get unread notifications count (CUSTOMER)")
    @GetMapping("/me/unread-count")
    public ResponseEntity<UnreadCountResponse> getUnreadCount(
            @Parameter(hidden = true) @CurrentSubject String userId
    ) {
        return ResponseEntity.ok(notificationService.getUnreadCount(userId));
    }

    @Operation(summary = "Mark a notification as read (CUSTOMER)")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Notification marked as read",
                    content = @Content(schema = @Schema(implementation = NotificationResponse.class))),
            @ApiResponse(responseCode = "404", description = "Notification not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Notification belongs to another user",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PatchMapping("/{id}/read")
    public ResponseEntity<NotificationResponse> markAsRead(
            @PathVariable UUID id,
            @Parameter(hidden = true) @CurrentSubject String userId
    ) {
        return ResponseEntity.ok(notificationService.markAsRead(id, userId));
    }

    @Operation(summary = "Mark all my notifications as read (CUSTOMER)")
    @PatchMapping("/me/read-all")
    public ResponseEntity<UnreadCountResponse> markAllAsRead(
            @Parameter(hidden = true) @CurrentSubject String userId
    ) {
        return ResponseEntity.ok(notificationService.markAllAsRead(userId));
    }

    @Operation(summary = "Delete one of my notifications (CUSTOMER)")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Notification deleted"),
            @ApiResponse(responseCode = "404", description = "Notification not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Notification belongs to another user",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteNotification(
            @PathVariable UUID id,
            @Parameter(hidden = true) @CurrentSubject String userId
    ) {
        notificationService.deleteNotification(id, userId);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Delete all my read notifications (CUSTOMER)")
    @DeleteMapping("/me/read")
    public ResponseEntity<Void> deleteReadNotifications(
            @Parameter(hidden = true) @CurrentSubject String userId
    ) {
        notificationService.deleteReadNotifications(userId);
        return ResponseEntity.noContent().build();
    }
}
