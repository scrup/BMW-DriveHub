package com.bmw.maintenance.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.bmw.maintenance.dto.MaintenanceCreateRequest;
import com.bmw.maintenance.dto.MaintenanceUpdateRequest;
import com.bmw.maintenance.entity.MaintenanceRequest;
import com.bmw.maintenance.entity.MaintenanceStatus;
import com.bmw.maintenance.repository.MaintenanceRepository;

@Service
public class MaintenanceService {

    private final MaintenanceRepository repository;

    public MaintenanceService(MaintenanceRepository repository) {
        this.repository = repository;
    }

    // create request
    public MaintenanceRequest create(
            MaintenanceCreateRequest request, String clientId) {

        MaintenanceRequest maintenance = new MaintenanceRequest();

        maintenance.setVehicleId(request.vehicleId());
        maintenance.setClientId(clientId);
        maintenance.setDescription(request.description());
        maintenance.setMaintenanceType(request.maintenanceType());
        maintenance.setPriority(request.priority());
        maintenance.setStatus(MaintenanceStatus.PENDING);
        maintenance.setCreatedAt(Instant.now());
        maintenance.setUpdatedAt(Instant.now());

        return repository.save(maintenance);
    }

    // get all
    public List<MaintenanceRequest> findAll() {
        return repository.findAll();
    }

    // get by id
    public MaintenanceRequest findById(String id) {
        return getRequest(id);
    }

    // filter by vehicle
    public List<MaintenanceRequest> findByVehicle(String vehicleId) {
        return repository.findByVehicleId(vehicleId);
    }

    // filter by client
    public List<MaintenanceRequest> findByClient(String clientId) {
        return repository.findByClientId(clientId);
    }

    // filter by technician
    public List<MaintenanceRequest> findByTechnician(String technicianId) {
        return repository.findByTechnicianId(technicianId);
    }

    // filter by status
    public List<MaintenanceRequest> findByStatus(MaintenanceStatus status) {
        return repository.findByStatus(status);
    }

    // update request
    public MaintenanceRequest update(
            String id, MaintenanceUpdateRequest request) {

        MaintenanceRequest maintenance = getRequest(id);

        if (maintenance.getStatus() != MaintenanceStatus.PENDING) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Only pending requests can be updated");
        }

        maintenance.setVehicleId(request.vehicleId());
        maintenance.setDescription(request.description());
        maintenance.setMaintenanceType(request.maintenanceType());
        maintenance.setPriority(request.priority());
        maintenance.setUpdatedAt(Instant.now());

        return repository.save(maintenance);
    }

    // delete request
    public void delete(String id) {
        MaintenanceRequest maintenance = getRequest(id);

        if (maintenance.getStatus() != MaintenanceStatus.PENDING) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Only pending requests can be deleted");
        }

        repository.delete(maintenance);
    }

    // assign technician
    public MaintenanceRequest assignTechnician(String id, String technicianId) {
        MaintenanceRequest maintenance = getRequest(id);

        if (maintenance.getStatus() != MaintenanceStatus.PENDING) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Technician can only be assigned to pending requests");
        }

        maintenance.setTechnicianId(technicianId);
        maintenance.setUpdatedAt(Instant.now());

        return repository.save(maintenance);
    }

    // schedule request
    public MaintenanceRequest schedule(String id, Instant scheduledDate) {
        MaintenanceRequest maintenance = getRequest(id);

        if (maintenance.getStatus() != MaintenanceStatus.PENDING) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Only pending requests can be scheduled");
        }

        if (maintenance.getTechnicianId() == null
                || maintenance.getTechnicianId().isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Assign a technician before scheduling");
        }

        if (scheduledDate == null || !scheduledDate.isAfter(Instant.now())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Scheduled date must be in the future");
        }

        maintenance.setScheduledDate(scheduledDate);
        maintenance.setStatus(MaintenanceStatus.SCHEDULED);
        maintenance.setUpdatedAt(Instant.now());

        return repository.save(maintenance);
    }

    // start intervention
    public MaintenanceRequest start(String id) {
        MaintenanceRequest maintenance = getRequest(id);

        if (maintenance.getStatus() != MaintenanceStatus.SCHEDULED) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Only scheduled requests can be started");
        }

        maintenance.setStatus(MaintenanceStatus.IN_PROGRESS);
        maintenance.setUpdatedAt(Instant.now());

        return repository.save(maintenance);
    }

    // complete intervention
    public MaintenanceRequest complete(
            String id, BigDecimal cost, String technicianReport) {

        MaintenanceRequest maintenance = getRequest(id);

        if (maintenance.getStatus() != MaintenanceStatus.IN_PROGRESS) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Only in-progress requests can be completed");
        }

        if (cost == null || cost.compareTo(BigDecimal.ZERO) < 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Cost must be zero or positive");
        }

        if (technicianReport == null || technicianReport.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Technician report is required");
        }

        maintenance.setCost(cost);
        maintenance.setTechnicianReport(technicianReport);
        maintenance.setCompletionDate(Instant.now());
        maintenance.setStatus(MaintenanceStatus.COMPLETED);
        maintenance.setUpdatedAt(Instant.now());

        return repository.save(maintenance);
    }

    // cancel request
    public MaintenanceRequest cancel(String id) {
        MaintenanceRequest maintenance = getRequest(id);

        if (maintenance.getStatus() != MaintenanceStatus.PENDING
                && maintenance.getStatus() != MaintenanceStatus.SCHEDULED) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Only pending or scheduled requests can be cancelled");
        }

        maintenance.setStatus(MaintenanceStatus.CANCELLED);
        maintenance.setUpdatedAt(Instant.now());

        return repository.save(maintenance);
    }

    // find or fail
    private MaintenanceRequest getRequest(String id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Maintenance request not found"));
    }
}
