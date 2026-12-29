package com.bmw.maintenance.dto;

import java.math.BigDecimal;
import java.time.Instant;

import com.bmw.maintenance.entity.MaintenancePriority;
import com.bmw.maintenance.entity.MaintenanceStatus;
import com.bmw.maintenance.entity.MaintenanceType;

public record MaintenanceResponse(
        String id,
        String vehicleId,
        String clientId,
        String description,
        MaintenanceType maintenanceType,
        MaintenancePriority priority,
        MaintenanceStatus status,
        String technicianId,
        Instant scheduledDate,
        Instant completionDate,
        BigDecimal cost,
        String technicianReport,
        Instant createdAt,
        Instant updatedAt) {
}
