package com.bmw.maintenance.event;

import java.math.BigDecimal;
import java.time.Instant;

import com.bmw.maintenance.entity.MaintenanceRequest;

public record MaintenanceCompletedEvent(
        String eventId,
        String eventType,
        int schemaVersion,
        String maintenanceId,
        String customerId,
        String vehicleId,
        BigDecimal totalCost,
        Instant occurredAt) {

    public static MaintenanceCompletedEvent from(MaintenanceRequest request) {
        return new MaintenanceCompletedEvent(
                request.getId() + ":maintenance.completed:v1",
                "maintenance.completed",
                1,
                request.getId(),
                request.getClientId(),
                request.getVehicleId(),
                request.getCost(),
                request.getCompletionDate());
    }
}
