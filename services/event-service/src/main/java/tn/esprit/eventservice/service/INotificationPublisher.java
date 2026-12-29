package tn.esprit.eventservice.service;

/**
 * Extensible notification transport abstraction.
 * Currently backed by {@link InAppNotificationPublisher}; can be extended to RabbitMQ without
 * modifying domain services.
 */
public interface INotificationPublisher {

    void publish(NotificationCommand command);
}
