package com.bmw.maintenance.dto;

import java.math.BigDecimal;
import java.time.Instant;

import com.bmw.maintenance.entity.MaintenancePriority;
import com.bmw.maintenance.entity.MaintenanceStatus;
import com.bmw.maintenance.entity.MaintenanceType;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Maintenance request details. vehicleModel is a snapshot from Vehicle Catalogue.")
public record MaintenanceResponse(
        String id,
        String vehicleId,
        String vehicleModel,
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
        TechnicianWorkReport workReport,
        Instant createdAt,
        Instant updatedAt) {
}
