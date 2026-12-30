package com.bmw.maintenance.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.bmw.maintenance.entity.MaintenanceRequest;
import com.bmw.maintenance.entity.MaintenanceStatus;
import com.bmw.maintenance.repository.MaintenanceRepository;

class MaintenanceCompletionEventTest {

    @Test
    void storesStableOutboxEventInSameMongoDocumentWhenEnabled() {
        MaintenanceRepository repository = mock(MaintenanceRepository.class);
        VehicleCatalogueLookupService vehicleCatalogue = mock(VehicleCatalogueLookupService.class);
        MaintenanceRequest request = new MaintenanceRequest();
        request.setId("maintenance-123");
        request.setClientId("customer-123");
        request.setVehicleId("vehicle-123");
        request.setStatus(MaintenanceStatus.IN_PROGRESS);
        when(repository.findById("maintenance-123")).thenReturn(Optional.of(request));
        when(repository.save(any(MaintenanceRequest.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        MaintenanceService service = new MaintenanceService(repository, vehicleCatalogue, true);
        MaintenanceRequest completed = service.complete(
                "maintenance-123", new BigDecimal("125.50"), "Replaced the brake pads.", "admin-123", true);

        assertThat(completed.getStatus()).isEqualTo(MaintenanceStatus.COMPLETED);
        assertThat(completed.getCompletionEvent()).isNotNull();
        assertThat(completed.getCompletionEvent().eventId())
                .isEqualTo("maintenance-123:maintenance.completed:v1");
        assertThat(completed.getCompletionEvent().eventType()).isEqualTo("maintenance.completed");
        assertThat(completed.getCompletionEvent().schemaVersion()).isEqualTo(1);
        assertThat(completed.getCompletionEvent().customerId()).isEqualTo("customer-123");
        assertThat(completed.getCompletionEvent().vehicleId()).isEqualTo("vehicle-123");
        assertThat(completed.getCompletionEvent().totalCost()).isEqualByComparingTo("125.50");
        assertThat(completed.isCompletionEventPublished()).isFalse();
        verify(repository).save(request);
    }

    @Test
    void leavesCompletionEventOutboxEmptyWhenFeatureIsDisabled() {
        MaintenanceRepository repository = mock(MaintenanceRepository.class);
        VehicleCatalogueLookupService vehicleCatalogue = mock(VehicleCatalogueLookupService.class);
        MaintenanceRequest request = new MaintenanceRequest();
        request.setId("maintenance-456");
        request.setClientId("customer-456");
        request.setVehicleId("vehicle-456");
        request.setStatus(MaintenanceStatus.IN_PROGRESS);
        when(repository.findById("maintenance-456")).thenReturn(Optional.of(request));
        when(repository.save(any(MaintenanceRequest.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        MaintenanceService service = new MaintenanceService(repository, vehicleCatalogue);
        MaintenanceRequest completed = service.complete(
                "maintenance-456", BigDecimal.ZERO, "Service inspection complete.", "admin-456", true);

        assertThat(completed.getStatus()).isEqualTo(MaintenanceStatus.COMPLETED);
        assertThat(completed.getCompletionEvent()).isNull();
    }
}
