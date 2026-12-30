package com.bmw.maintenance.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.bmw.maintenance.dto.MaintenanceCreateRequest;
import com.bmw.maintenance.dto.MaintenanceUpdateRequest;
import com.bmw.maintenance.entity.MaintenanceRequest;
import com.bmw.maintenance.dto.TechnicianWorkReport;
import com.bmw.maintenance.entity.MaintenanceStatus;
import com.bmw.maintenance.event.MaintenanceCompletedEvent;
import com.bmw.maintenance.repository.MaintenanceRepository;

@Service
public class MaintenanceService {

    private final MaintenanceRepository repository;
    private final VehicleCatalogueLookupService vehicleCatalogue;
    private final boolean completionEventsEnabled;

    public MaintenanceService(
            MaintenanceRepository repository,
            VehicleCatalogueLookupService vehicleCatalogue) {
        this(repository, vehicleCatalogue, false);
    }

    @Autowired
    public MaintenanceService(
            MaintenanceRepository repository,
            VehicleCatalogueLookupService vehicleCatalogue,
            @Value("${maintenance.events.enabled:false}") boolean completionEventsEnabled) {
        this.repository = repository;
        this.vehicleCatalogue = vehicleCatalogue;
        this.completionEventsEnabled = completionEventsEnabled;
    }

    // create request
    public MaintenanceRequest create(
            MaintenanceCreateRequest request, String clientId) {

        var vehicle = vehicleCatalogue.requireVehicle(request.vehicleId());
        MaintenanceRequest maintenance = new MaintenanceRequest();

        maintenance.setVehicleId(request.vehicleId());
        maintenance.setVehicleModel(vehicle.model());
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
            String id, MaintenanceUpdateRequest request, String actorId, boolean admin) {

        MaintenanceRequest maintenance = getRequest(id);
        requireOwnerOrAdmin(maintenance, actorId, admin);
        var vehicle = request.vehicleId().equals(maintenance.getVehicleId())
                ? null : vehicleCatalogue.requireVehicle(request.vehicleId());

        if (!admin && maintenance.getStatus() != MaintenanceStatus.PENDING) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Only pending requests can be updated");
        }

        maintenance.setVehicleId(request.vehicleId());
        if (vehicle != null) {
            maintenance.setVehicleModel(vehicle.model());
        }
        maintenance.setDescription(request.description());
        maintenance.setMaintenanceType(request.maintenanceType());
        maintenance.setPriority(request.priority());
        if (admin && request.clientId() != null && !request.clientId().isBlank()) {
            maintenance.setClientId(request.clientId().trim());
        }
        maintenance.setUpdatedAt(Instant.now());

        return repository.save(maintenance);
    }

    // delete request
    public void delete(String id, String actorId, boolean admin) {
        MaintenanceRequest maintenance = getRequest(id);
        requireOwnerOrAdmin(maintenance, actorId, admin);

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
    public MaintenanceRequest start(String id, String actorId, boolean admin) {
        MaintenanceRequest maintenance = getRequest(id);
        requireTechnicianOrAdmin(maintenance, actorId, admin);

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
            String id, BigDecimal cost, String technicianReport, String actorId, boolean admin) {
        return complete(id, cost, technicianReport, actorId, admin, null);
    }

    public MaintenanceRequest complete(
            String id, BigDecimal cost, String technicianReport, String actorId, boolean admin,
            TechnicianWorkReport workReport) {

        MaintenanceRequest maintenance = getRequest(id);
        requireTechnicianOrAdmin(maintenance, actorId, admin);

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
        maintenance.setWorkReport(workReport);
        maintenance.setCompletionDate(Instant.now());
        maintenance.setStatus(MaintenanceStatus.COMPLETED);
        maintenance.setUpdatedAt(Instant.now());
        if (completionEventsEnabled) {
            maintenance.setCompletionEvent(MaintenanceCompletedEvent.from(maintenance));
            maintenance.setCompletionEventPublished(false);
        }

        return repository.save(maintenance);
    }

    // cancel request
    public MaintenanceRequest cancel(String id, String actorId, boolean admin) {
        MaintenanceRequest maintenance = getRequest(id);
        requireOwnerOrAdmin(maintenance, actorId, admin);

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

    private void requireOwnerOrAdmin(MaintenanceRequest maintenance, String actorId, boolean admin) {
        if (!admin && (actorId == null || !actorId.equals(maintenance.getClientId()))) {
            throw new org.springframework.security.access.AccessDeniedException(
                    "You can only manage your own maintenance requests");
        }
    }

    private void requireTechnicianOrAdmin(MaintenanceRequest maintenance, String actorId, boolean admin) {
        if (!admin && (actorId == null || !actorId.equals(maintenance.getTechnicianId()))) {
            throw new org.springframework.security.access.AccessDeniedException(
                    "Only the assigned technician can work on this maintenance request");
        }
    }
}
