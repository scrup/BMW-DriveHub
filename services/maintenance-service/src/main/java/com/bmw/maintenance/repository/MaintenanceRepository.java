package com.bmw.maintenance.repository;

import java.util.List;

import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import com.bmw.maintenance.entity.MaintenanceRequest;
import com.bmw.maintenance.entity.MaintenanceStatus;

@Repository
public interface MaintenanceRepository
        extends MongoRepository<MaintenanceRequest, String> {

    List<MaintenanceRequest> findByVehicleId(String vehicleId);

    List<MaintenanceRequest> findByClientId(String clientId);

    List<MaintenanceRequest> findByTechnicianId(String technicianId);

    List<MaintenanceRequest> findByStatus(MaintenanceStatus status);

    List<MaintenanceRequest> findByStatusAndCompletionEventPublishedFalseAndCompletionEventIsNotNull(
            MaintenanceStatus status);
}
