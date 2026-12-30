package com.bmw.maintenance.event;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.MessagePostProcessor;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import com.bmw.maintenance.entity.MaintenanceRequest;
import com.bmw.maintenance.entity.MaintenanceStatus;
import com.bmw.maintenance.repository.MaintenanceRepository;

class RabbitMaintenanceCompletionEventPublisherTest {

    @Test
    void confirmsAndMarksAnOutboxEventAsPublished() {
        MaintenanceRepository repository = mock(MaintenanceRepository.class);
        RabbitTemplate rabbit = mock(RabbitTemplate.class);
        MaintenanceRequest request = completedRequest();
        when(repository.findByStatusAndCompletionEventPublishedFalseAndCompletionEventIsNotNull(
                MaintenanceStatus.COMPLETED)).thenReturn(List.of(request));
        doAnswer(invocation -> {
            CorrelationData correlation = invocation.getArgument(4);
            correlation.getFuture().complete(new CorrelationData.Confirm(true, null));
            return null;
        }).when(rabbit).convertAndSend(
                eq("bmw.events"),
                eq("maintenance.completed"),
                eq(request.getCompletionEvent()),
                any(MessagePostProcessor.class),
                any(CorrelationData.class));

        RabbitMaintenanceCompletionEventPublisher publisher =
                new RabbitMaintenanceCompletionEventPublisher(repository, rabbit, "bmw.events", "maintenance.completed");
        publisher.publishPendingEvents();

        verify(repository).save(request);
        org.assertj.core.api.Assertions.assertThat(request.isCompletionEventPublished()).isTrue();
    }

    @Test
    void leavesAnUnconfirmedEventPendingForTheNextRetry() {
        MaintenanceRepository repository = mock(MaintenanceRepository.class);
        RabbitTemplate rabbit = mock(RabbitTemplate.class);
        MaintenanceRequest request = completedRequest();
        when(repository.findByStatusAndCompletionEventPublishedFalseAndCompletionEventIsNotNull(
                MaintenanceStatus.COMPLETED)).thenReturn(List.of(request));
        doAnswer(invocation -> {
            CorrelationData correlation = invocation.getArgument(4);
            correlation.getFuture().complete(new CorrelationData.Confirm(false, "nack"));
            return null;
        }).when(rabbit).convertAndSend(
                eq("bmw.events"),
                eq("maintenance.completed"),
                eq(request.getCompletionEvent()),
                any(MessagePostProcessor.class),
                any(CorrelationData.class));

        RabbitMaintenanceCompletionEventPublisher publisher =
                new RabbitMaintenanceCompletionEventPublisher(repository, rabbit, "bmw.events", "maintenance.completed");
        publisher.publishPendingEvents();

        verify(repository, never()).save(request);
        org.assertj.core.api.Assertions.assertThat(request.isCompletionEventPublished()).isFalse();
    }

    private MaintenanceRequest completedRequest() {
        MaintenanceRequest request = new MaintenanceRequest();
        request.setId("maintenance-event-test");
        request.setClientId("customer-event-test");
        request.setVehicleId("7dc098b9-0f1e-4eef-82fc-244446177f52");
        request.setCost(new BigDecimal("42.00"));
        request.setCompletionDate(Instant.parse("2026-12-29T12:00:00Z"));
        request.setStatus(MaintenanceStatus.COMPLETED);
        request.setCompletionEvent(MaintenanceCompletedEvent.from(request));
        return request;
    }
}
