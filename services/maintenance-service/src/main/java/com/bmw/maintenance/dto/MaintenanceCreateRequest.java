package com.bmw.maintenance.dto;

import com.bmw.maintenance.entity.MaintenancePriority;
import com.bmw.maintenance.entity.MaintenanceType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Pattern;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "A maintenance request. clientId is required for admin-created requests and ignored for the authenticated customer.")
public record MaintenanceCreateRequest(
        @NotBlank @Size(max = 100) String vehicleId,
        @NotBlank @Size(min = 10, max = 2000) @Pattern(regexp = "(?s).*\\p{L}.*", message = "Description must include text") String description,
        @NotNull MaintenanceType maintenanceType,
        @NotNull MaintenancePriority priority,
        @Size(max = 100) String clientId) {
}
