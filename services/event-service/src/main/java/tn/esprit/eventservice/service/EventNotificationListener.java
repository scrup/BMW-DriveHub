package tn.esprit.eventservice.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Listens for internal Spring {@link NotificationCommand} events strictly AFTER_COMMIT
 * so rolled-back business operations never generate notifications.
 */
@Component
@RequiredArgsConstructor
public class EventNotificationListener {

    private final INotificationPublisher notificationPublisher;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = false)
    public void onNotificationCommand(NotificationCommand command) {
        notificationPublisher.publish(command);
    }
}
