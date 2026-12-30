
package com.bmw.maintenance.mapper;

import org.springframework.stereotype.Component;

import com.bmw.maintenance.dto.MaintenanceResponse;
import com.bmw.maintenance.entity.MaintenanceRequest;

@Component
public class MaintenanceMapper {

    // convert entity to dto
    public MaintenanceResponse toResponse(MaintenanceRequest request) {

        return new MaintenanceResponse(
                request.getId(),
                request.getVehicleId(),
                request.getVehicleModel(),
                request.getClientId(),
                request.getDescription(),
                request.getMaintenanceType(),
                request.getPriority(),
                request.getStatus(),
                request.getTechnicianId(),
                request.getScheduledDate(),
                request.getCompletionDate(),
                request.getCost(),
                request.getTechnicianReport(),
                request.getWorkReport(),
                request.getCreatedAt(),
                request.getUpdatedAt()
        );
    }
}
