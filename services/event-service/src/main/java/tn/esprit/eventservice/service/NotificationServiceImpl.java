package tn.esprit.eventservice.service;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.eventservice.dto.NotificationResponse;
import tn.esprit.eventservice.dto.PageResponse;
import tn.esprit.eventservice.dto.UnreadCountResponse;
import tn.esprit.eventservice.entity.Notification;
import tn.esprit.eventservice.enums.NotificationType;
import tn.esprit.eventservice.exception.BusinessException;
import tn.esprit.eventservice.exception.ConflictException;
import tn.esprit.eventservice.exception.ResourceNotFoundException;
import tn.esprit.eventservice.mapper.NotificationMapper;
import tn.esprit.eventservice.repository.NotificationRepository;
import tn.esprit.eventservice.repository.NotificationSpecifications;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class NotificationServiceImpl implements INotificationService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_USER_ID_LENGTH = 64;
    private static final Sort DEFAULT_SORT =
            Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id"));

    private final NotificationRepository notificationRepository;
    private final NotificationMapper notificationMapper;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<NotificationResponse> getMyNotifications(
            String userId,
            Boolean read,
            NotificationType type,
            int page,
            int pageSize
    ) {
        String normalizedUserId = normalizeUserId(userId);
        if (page < 1) {
            throw new BusinessException("INVALID_PAGINATION", "Page number must be greater than or equal to 1.");
        }
        if (pageSize < 1 || pageSize > MAX_PAGE_SIZE) {
            throw new BusinessException(
                    "INVALID_PAGINATION",
                    "Page size must be between 1 and " + MAX_PAGE_SIZE + "."
            );
        }

        Pageable pageable = PageRequest.of(page - 1, pageSize, DEFAULT_SORT);
        Page<Notification> springPage = notificationRepository.findAll(
                NotificationSpecifications.forUser(normalizedUserId, read, type),
                pageable
        );

        List<NotificationResponse> items = springPage.getContent().stream()
                .map(notificationMapper::toResponse)
                .toList();
        return PageResponse.from(springPage, items);
    }

    @Override
    @Transactional(readOnly = true)
    public UnreadCountResponse getUnreadCount(String userId) {
        String normalizedUserId = normalizeUserId(userId);
        return new UnreadCountResponse(notificationRepository.countByUserIdAndReadAtIsNull(normalizedUserId));
    }

    @Override
    @Transactional
    public NotificationResponse markAsRead(UUID notificationId, String userId) {
        String normalizedUserId = normalizeUserId(userId);
        Notification notification = notificationRepository.findById(notificationId)
                .orElseThrow(() -> notificationNotFound(notificationId));

        ensureOwnership(notification, normalizedUserId);

        if (notification.getReadAt() == null) {
            notification.setReadAt(Instant.now());
            notification = notificationRepository.saveAndFlush(notification);
        }
        return notificationMapper.toResponse(notification);
    }

    @Override
    @Transactional
    public UnreadCountResponse markAllAsRead(String userId) {
        String normalizedUserId = normalizeUserId(userId);
        notificationRepository.markAllAsReadByUserId(normalizedUserId, Instant.now());
        return new UnreadCountResponse(0L);
    }

    @Override
    @Transactional
    public void deleteNotification(UUID notificationId, String userId) {
        String normalizedUserId = normalizeUserId(userId);
        Notification notification = notificationRepository.findById(notificationId)
                .orElseThrow(() -> notificationNotFound(notificationId));

        ensureOwnership(notification, normalizedUserId);
        notificationRepository.delete(notification);
    }

    @Override
    @Transactional
    public void deleteReadNotifications(String userId) {
        String normalizedUserId = normalizeUserId(userId);
        notificationRepository.deleteReadByUserId(normalizedUserId);
    }

    private void ensureOwnership(Notification notification, String userId) {
        if (!Objects.equals(notification.getUserId(), userId)) {
            throw new ConflictException(
                    "NOTIFICATION_OWNERSHIP_MISMATCH",
                    "You do not have permission to access or modify this notification."
            );
        }
    }

    private String normalizeUserId(String userId) {
        if (userId == null || userId.isBlank()) {
            throw new BusinessException("INVALID_USER_ID", "User identifier is required.");
        }
        String trimmed = userId.trim();
        if (trimmed.length() > MAX_USER_ID_LENGTH) {
            throw new BusinessException(
                    "INVALID_USER_ID",
                    "User identifier must not exceed " + MAX_USER_ID_LENGTH + " characters."
            );
        }
        return trimmed;
    }

    private ResourceNotFoundException notificationNotFound(UUID id) {
        return new ResourceNotFoundException("NOTIFICATION_NOT_FOUND", "Notification not found with id: " + id);
    }
}
