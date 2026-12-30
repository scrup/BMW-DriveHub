
package com.bmw.maintenance.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import com.bmw.maintenance.dto.AssignTechnicianRequest;
import com.bmw.maintenance.dto.CompleteMaintenanceRequest;
import com.bmw.maintenance.dto.MaintenanceCreateRequest;
import com.bmw.maintenance.dto.MaintenanceResponse;
import com.bmw.maintenance.dto.MaintenanceUpdateRequest;
import com.bmw.maintenance.dto.ScheduleMaintenanceRequest;
import com.bmw.maintenance.entity.MaintenanceRequest;
import com.bmw.maintenance.mapper.MaintenanceMapper;
import com.bmw.maintenance.service.MaintenanceService;

import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/maintenance")
@Tag(name = "Maintenance Service", description = "Customer, administrator and assigned technician operations.")
@ApiResponses({
        @ApiResponse(responseCode = "400", description = "Invalid request body or field values"),
        @ApiResponse(responseCode = "401", description = "Missing, invalid or expired authentication"),
        @ApiResponse(responseCode = "403", description = "Authenticated role or ownership is not allowed"),
        @ApiResponse(responseCode = "404", description = "Maintenance request or catalogue vehicle not found"),
        @ApiResponse(responseCode = "409", description = "Request status does not permit this operation"),
        @ApiResponse(responseCode = "503", description = "Vehicle catalogue or required dependency is unavailable")
})
public class MaintenanceController {

    private final MaintenanceService service;
    private final MaintenanceMapper mapper;

    public MaintenanceController(
            MaintenanceService service,
            MaintenanceMapper mapper) {
        this.service = service;
        this.mapper = mapper;
    }

    // create request
    @PostMapping
    @Operation(summary = "Create a maintenance request", description = "Customers create for themselves. Administrators must provide a clientId.")
    @PreAuthorize("hasAnyRole('CUSTOMER', 'ADMIN')")
    public ResponseEntity<MaintenanceResponse> create(
            @Valid @RequestBody MaintenanceCreateRequest request,
            Authentication authentication) {

        String subject = getSubject(authentication);
        String clientId;
        if (hasRole(authentication, "ADMIN")) {
            if (request.clientId() == null || request.clientId().isBlank()) {
                throw new org.springframework.web.server.ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "Select the customer for this maintenance request");
            }
            clientId = request.clientId();
        } else {
            if (request.clientId() != null
                    && !request.clientId().isBlank()
                    && !subject.equals(request.clientId())) {
                throw new AccessDeniedException(
                        "Customers cannot create requests for another client");
            }
            clientId = subject;
        }

        MaintenanceRequest saved = service.create(request, clientId);

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(mapper.toResponse(saved));
    }

    // get all
    @GetMapping
    @Operation(summary = "List all maintenance requests (admin)")
    @PreAuthorize("hasRole('ADMIN')")
    public List<MaintenanceResponse> findAll() {
        return service.findAll().stream()
                .map(mapper::toResponse)
                .toList();
    }

    // get my requests
    @GetMapping("/my-requests")
    @Operation(summary = "List requests for the current customer or assigned technician")
    @PreAuthorize("hasAnyRole('CUSTOMER', 'ADMIN', 'TECHNICIEN')")
    public List<MaintenanceResponse> findMyRequests(
            Authentication authentication) {

        String subject = getSubject(authentication);
        List<MaintenanceRequest> requests = hasRole(authentication, "TECHNICIEN")
                ? service.findByTechnician(subject)
                : service.findByClient(subject);
        return requests.stream()
                .map(mapper::toResponse)
                .toList();
    }

    // get by id
    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public MaintenanceResponse findById(@PathVariable String id) {
        return mapper.toResponse(service.findById(id));
    }

    // update request
    @PutMapping("/{id}")
    @Operation(summary = "Update a pending customer request or any request as admin")
    @PreAuthorize("hasAnyRole('CUSTOMER', 'ADMIN')")
    public MaintenanceResponse update(
            @PathVariable String id,
            @Valid @RequestBody MaintenanceUpdateRequest request,
            Authentication authentication) {

        return mapper.toResponse(service.update(id, request, getSubject(authentication), hasRole(authentication, "ADMIN")));
    }

    // delete request
    @DeleteMapping("/{id}")
    @Operation(summary = "Delete a pending request owned by the caller or any pending request as admin")
    @PreAuthorize("hasAnyRole('CUSTOMER', 'ADMIN')")
    public ResponseEntity<Void> delete(@PathVariable String id, Authentication authentication) {
        service.delete(id, getSubject(authentication), hasRole(authentication, "ADMIN"));
        return ResponseEntity.noContent().build();
    }

    // assign technician
    @PatchMapping("/{id}/assign")
    @Operation(summary = "Assign a technician to a pending request (admin)")
    @PreAuthorize("hasRole('ADMIN')")
    public MaintenanceResponse assignTechnician(
            @PathVariable String id,
            @Valid @RequestBody AssignTechnicianRequest request) {

        return mapper.toResponse(
                service.assignTechnician(id, request.technicianId()));
    }

    // schedule request
    @PatchMapping("/{id}/schedule")
    @Operation(summary = "Schedule a request with an assigned technician (admin)")
    @PreAuthorize("hasRole('ADMIN')")
    public MaintenanceResponse schedule(
            @PathVariable String id,
            @Valid @RequestBody ScheduleMaintenanceRequest request) {

        return mapper.toResponse(
                service.schedule(id, request.scheduledDate()));
    }

    // start intervention
    @PatchMapping("/{id}/start")
    @Operation(summary = "Start an assigned intervention (technician or admin)")
    @PreAuthorize("hasAnyRole('ADMIN', 'TECHNICIEN')")
    public MaintenanceResponse start(@PathVariable String id, Authentication authentication) {
        return mapper.toResponse(service.start(
                id, getSubject(authentication), hasRole(authentication, "ADMIN")));
    }

    // complete intervention
    @PatchMapping("/{id}/complete")
    @Operation(summary = "Complete an in-progress intervention and record its report")
    @PreAuthorize("hasAnyRole('ADMIN', 'TECHNICIEN')")
    public MaintenanceResponse complete(
            @PathVariable String id,
            @Valid @RequestBody CompleteMaintenanceRequest request,
            Authentication authentication) {

        return mapper.toResponse(service.complete(
            id, request.cost(), request.technicianReport(), getSubject(authentication), hasRole(authentication, "ADMIN"), request.workReport()));
    }

    // cancel request
    @PatchMapping("/{id}/cancel")
    @Operation(summary = "Cancel a pending or scheduled request")
    @PreAuthorize("hasAnyRole('CUSTOMER', 'ADMIN')")
    public MaintenanceResponse cancel(@PathVariable String id, Authentication authentication) {
        return mapper.toResponse(service.cancel(id, getSubject(authentication), hasRole(authentication, "ADMIN")));
    }

    private String getSubject(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new BadCredentialsException("Authentication required");
        }
        Object principal = authentication.getPrincipal();
        if (principal instanceof Jwt jwt
                && jwt.getSubject() != null
                && !jwt.getSubject().isBlank()) {
            return jwt.getSubject();
        }
        String name = authentication.getName();
        if (name != null && !name.isBlank()) {
            return name;
        }
        throw new BadCredentialsException("Authenticated subject is missing");
    }

    // check current role
    private boolean hasRole(Authentication authentication, String role) {
        if (authentication == null) {
            return false;
        }
        return authentication.getAuthorities().stream()
                .anyMatch(authority ->
                        authority.getAuthority().equals("ROLE_" + role));
    }

}
