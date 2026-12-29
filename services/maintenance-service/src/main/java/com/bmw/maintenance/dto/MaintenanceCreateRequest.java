package com.bmw.maintenance.dto;

import com.bmw.maintenance.entity.MaintenancePriority;
import com.bmw.maintenance.entity.MaintenanceType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record MaintenanceCreateRequest(
        @NotBlank @Size(max = 100) String vehicleId,
        @NotBlank @Size(max = 2000) String description,
        @NotNull MaintenanceType maintenanceType,
        @NotNull MaintenancePriority priority) {
}
