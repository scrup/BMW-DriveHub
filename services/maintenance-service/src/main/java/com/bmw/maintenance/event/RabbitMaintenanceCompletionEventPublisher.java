package com.bmw.maintenance.event;

import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.bmw.maintenance.entity.MaintenanceRequest;
import com.bmw.maintenance.entity.MaintenanceStatus;
import com.bmw.maintenance.repository.MaintenanceRepository;

@Component
@ConditionalOnProperty(prefix = "maintenance.events", name = "enabled", havingValue = "true")
public class RabbitMaintenanceCompletionEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(RabbitMaintenanceCompletionEventPublisher.class);

    private final MaintenanceRepository repository;
    private final RabbitTemplate rabbitTemplate;
    private final String exchange;
    private final String routingKey;

    public RabbitMaintenanceCompletionEventPublisher(
            MaintenanceRepository repository,
            RabbitTemplate rabbitTemplate,
            @Value("${maintenance.events.exchange:bmw.events}") String exchange,
            @Value("${maintenance.events.routing-key:maintenance.completed}") String routingKey) {
        this.repository = repository;
        this.rabbitTemplate = rabbitTemplate;
        this.exchange = exchange;
        this.routingKey = routingKey;
    }

    @Scheduled(fixedDelayString = "${maintenance.events.retry-delay:5000}")
    public void publishPendingEvents() {
        repository.findByStatusAndCompletionEventPublishedFalseAndCompletionEventIsNotNull(
                        MaintenanceStatus.COMPLETED)
                .forEach(this::publishOne);
    }

    private void publishOne(MaintenanceRequest request) {
        var event = request.getCompletionEvent();
        try {
            CorrelationData correlation = new CorrelationData(event.eventId());
            rabbitTemplate.convertAndSend(
                    exchange,
                    routingKey,
                    event,
                    message -> {
                        message.getMessageProperties().setMessageId(event.eventId());
                        message.getMessageProperties().setDeliveryMode(
                                org.springframework.amqp.core.MessageDeliveryMode.PERSISTENT);
                        message.getMessageProperties().setContentType("application/json");
                        return message;
                    },
                    correlation);

            var confirm = correlation.getFuture().get(5, TimeUnit.SECONDS);
            if (!confirm.isAck()) {
                throw new IllegalStateException("RabbitMQ rejected the maintenance completion event");
            }
            if (correlation.getReturned() != null) {
                throw new IllegalStateException("RabbitMQ had no queue bound to the maintenance routing key");
            }

            request.setCompletionEventPublished(true);
            repository.save(request);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            log.warn("Interrupted while publishing maintenance completion event {}", event.eventId());
        } catch (Exception exception) {
            // The event remains embedded in the maintenance document and is retried next cycle.
            log.warn("Maintenance completion event {} remains pending for retry", event.eventId(), exception);
        }
    }
}
