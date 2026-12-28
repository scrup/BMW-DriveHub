
package com.bmw.maintenance.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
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

@RestController
@RequestMapping("/api/maintenance")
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
    @PreAuthorize("hasRole('CLIENT')")
    public ResponseEntity<MaintenanceResponse> create(
            @Valid @RequestBody MaintenanceCreateRequest request,
            @AuthenticationPrincipal Jwt jwt) {

        MaintenanceRequest saved = service.create(request, jwt.getSubject());

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(mapper.toResponse(saved));
    }

    // get all
    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'TECHNICIEN')")
    public List<MaintenanceResponse> findAll(
            @AuthenticationPrincipal Jwt jwt) {

        List<MaintenanceRequest> requests;

        if (hasRole("ADMIN")) {
            requests = service.findAll();
        } else {
            requests = service.findByTechnician(jwt.getSubject());
        }

        return requests.stream()
                .map(mapper::toResponse)
                .toList();
    }

    // get my requests
    @GetMapping("/my-requests")
    @PreAuthorize("hasRole('CLIENT')")
    public List<MaintenanceResponse> findMyRequests(
            @AuthenticationPrincipal Jwt jwt) {

        return service.findByClient(jwt.getSubject()).stream()
                .map(mapper::toResponse)
                .toList();
    }

    // get by id
    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'TECHNICIEN', 'CLIENT')")
    public MaintenanceResponse findById(
            @PathVariable String id,
            @AuthenticationPrincipal Jwt jwt) {

        MaintenanceRequest request = service.findById(id);
        checkReadAccess(request, jwt);

        return mapper.toResponse(request);
    }

    // update request
    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'CLIENT')")
    public MaintenanceResponse update(
            @PathVariable String id,
            @Valid @RequestBody MaintenanceUpdateRequest request,
            @AuthenticationPrincipal Jwt jwt) {

        MaintenanceRequest existing = service.findById(id);
        checkOwnerOrAdmin(existing, jwt);

        return mapper.toResponse(service.update(id, request));
    }

    // delete request
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'CLIENT')")
    public ResponseEntity<Void> delete(
            @PathVariable String id,
            @AuthenticationPrincipal Jwt jwt) {

        MaintenanceRequest existing = service.findById(id);
        checkOwnerOrAdmin(existing, jwt);

        service.delete(id);
        return ResponseEntity.noContent().build();
    }

    // assign technician
    @PatchMapping("/{id}/assign")
    @PreAuthorize("hasRole('ADMIN')")
    public MaintenanceResponse assignTechnician(
            @PathVariable String id,
            @Valid @RequestBody AssignTechnicianRequest request) {

        return mapper.toResponse(
                service.assignTechnician(id, request.technicianId()));
    }

    // schedule request
    @PatchMapping("/{id}/schedule")
    @PreAuthorize("hasRole('ADMIN')")
    public MaintenanceResponse schedule(
            @PathVariable String id,
            @Valid @RequestBody ScheduleMaintenanceRequest request) {

        return mapper.toResponse(
                service.schedule(id, request.scheduledDate()));
    }

    // start intervention
    @PatchMapping("/{id}/start")
    @PreAuthorize("hasAnyRole('ADMIN', 'TECHNICIEN')")
    public MaintenanceResponse start(
            @PathVariable String id,
            @AuthenticationPrincipal Jwt jwt) {

        MaintenanceRequest existing = service.findById(id);
        checkTechnicianAccess(existing, jwt);

        return mapper.toResponse(service.start(id));
    }

    // complete intervention
    @PatchMapping("/{id}/complete")
    @PreAuthorize("hasAnyRole('ADMIN', 'TECHNICIEN')")
    public MaintenanceResponse complete(
            @PathVariable String id,
            @Valid @RequestBody CompleteMaintenanceRequest request,
            @AuthenticationPrincipal Jwt jwt) {

        MaintenanceRequest existing = service.findById(id);
        checkTechnicianAccess(existing, jwt);

        return mapper.toResponse(service.complete(
                id, request.cost(), request.technicianReport()));
    }

    // cancel request
    @PatchMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('ADMIN', 'CLIENT')")
    public MaintenanceResponse cancel(
            @PathVariable String id,
            @AuthenticationPrincipal Jwt jwt) {

        MaintenanceRequest existing = service.findById(id);
        checkOwnerOrAdmin(existing, jwt);

        return mapper.toResponse(service.cancel(id));
    }

    // check read permission
    private void checkReadAccess(MaintenanceRequest request, Jwt jwt) {
        if (hasRole("ADMIN") || hasRole("TECHNICIEN")) {
            if (hasRole("TECHNICIEN")
                    && !hasRole("ADMIN")
                    && !jwt.getSubject().equals(request.getTechnicianId())) {
                throw new AccessDeniedException(
                        "This intervention is not assigned to you");
            }
            return;
        }

        checkOwnerOrAdmin(request, jwt);
    }

    // check client ownership
    private void checkOwnerOrAdmin(MaintenanceRequest request, Jwt jwt) {
        if (!hasRole("ADMIN")
                && !jwt.getSubject().equals(request.getClientId())) {
            throw new AccessDeniedException(
                    "You cannot access another client's request");
        }
    }

    // check technician assignment
    private void checkTechnicianAccess(
            MaintenanceRequest request, Jwt jwt) {

        if (!hasRole("ADMIN")
                && !jwt.getSubject().equals(request.getTechnicianId())) {
            throw new AccessDeniedException(
                    "This intervention is not assigned to you");
        }
    }

    // check current role
    private boolean hasRole(String role) {
        Authentication authentication =
                SecurityContextHolder.getContext().getAuthentication();

        return authentication.getAuthorities().stream()
                .anyMatch(authority ->
                        authority.getAuthority().equals("ROLE_" + role));
    }

}
