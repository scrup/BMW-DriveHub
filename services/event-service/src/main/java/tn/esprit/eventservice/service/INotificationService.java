package tn.esprit.eventservice.service;

import tn.esprit.eventservice.dto.NotificationResponse;
import tn.esprit.eventservice.dto.PageResponse;
import tn.esprit.eventservice.dto.UnreadCountResponse;
import tn.esprit.eventservice.enums.NotificationType;

import java.util.UUID;

public interface INotificationService {

    PageResponse<NotificationResponse> getMyNotifications(
            String userId,
            Boolean read,
            NotificationType type,
            int page,
            int pageSize
    );

    UnreadCountResponse getUnreadCount(String userId);

    NotificationResponse markAsRead(UUID notificationId, String userId);

    UnreadCountResponse markAllAsRead(String userId);

    void deleteNotification(UUID notificationId, String userId);

    void deleteReadNotifications(String userId);
}
