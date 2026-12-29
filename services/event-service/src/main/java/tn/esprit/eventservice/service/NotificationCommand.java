package tn.esprit.eventservice.service;

import tn.esprit.eventservice.enums.NotificationType;

import java.util.UUID;

/**
 * Internal Spring domain event & dispatch payload for in-app notifications.
 * Designed as an immutable record so a future RabbitMQ publisher can serialize it directly.
 */
public record NotificationCommand(
        String userId,
        UUID eventId,
        NotificationType type,
        String title,
        String message,
        String actionUrl,
        String dedupKey
) {
}
