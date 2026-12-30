package tn.esprit.eventservice.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.eventservice.entity.Notification;
import tn.esprit.eventservice.repository.NotificationRepository;

@Service
@RequiredArgsConstructor
@Slf4j
public class InAppNotificationPublisher implements INotificationPublisher {

    private final NotificationRepository notificationRepository;

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void publish(NotificationCommand command) {
        if (command == null || command.userId() == null || command.userId().isBlank()) {
            return;
        }
        String dedupKey = command.dedupKey();
        if (dedupKey != null && notificationRepository.existsByDedupKey(dedupKey)) {
            return;
        }

        Notification notification = Notification.builder()
                .userId(command.userId().trim())
                .eventId(command.eventId())
                .type(command.type())
                .title(command.title())
                .message(command.message())
                .actionUrl(command.actionUrl())
                .dedupKey(dedupKey)
                .build();

        try {
            notificationRepository.saveAndFlush(notification);
        } catch (DataIntegrityViolationException ex) {
            // Idempotent under concurrent duplicate delivery with the same dedupKey.
            log.debug("Duplicate notification suppressed for dedupKey={}", dedupKey);
        }
    }
}
