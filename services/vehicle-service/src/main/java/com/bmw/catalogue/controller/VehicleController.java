package com.bmw.catalogue.controller;

import com.bmw.catalogue.dto.request.*;
import com.bmw.catalogue.dto.response.*;
import com.bmw.catalogue.service.VehicleService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.*;
import java.net.URI;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springdoc.core.annotations.ParameterObject;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@Profile("!bootstrap")
@RequiredArgsConstructor
public class VehicleController {
    private final VehicleService service;

    @GetMapping({ "/vehicles", "/vehicles/search" })
    public PaginatedResponse<VehicleResponse> list(
            @Valid @ParameterObject @ModelAttribute VehicleFilterRequest filter) {
        return service.list(filter);
    }

    @PostMapping("/vehicles/compare")
    public List<VehicleResponse> compare(@Valid @RequestBody CompareVehiclesRequest request) {
        return service.compare(request);
    }

    @PostMapping("/models/compare")
    public List<VehicleComparisonResponse> compareModels(@Valid @RequestBody CompareVehiclesRequest request) {
        return service.compareModels(request);
    }

    @GetMapping("/vehicles/compare")
    public List<VehicleResponse> compareByIds(@RequestParam List<UUID> ids) {
        return service.compare(new CompareVehiclesRequest(ids));
    }

    @GetMapping("/vehicles/{id}")
    public VehicleResponse getById(@PathVariable UUID id) {
        return service.getById(id);
    }

    @PostMapping("/vehicles")
    public ResponseEntity<VehicleResponse> create(@Valid @RequestBody CreateVehicleRequest request) {
        var result = service.create(request);
        return ResponseEntity.created(URI.create("/api/v1/vehicles/" + result.id())).body(result);
    }

    @PutMapping("/vehicles/{id}")
    public VehicleResponse update(@PathVariable UUID id, @Valid @RequestBody UpdateVehicleRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping("/vehicles/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@PathVariable UUID id) {
        service.remove(id);
    }

    @PatchMapping("/vehicles/{id}/availability")
    public VehicleResponse updateAvailability(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateAvailabilityRequest request) {
        return service.updateAvailability(id, request);
    }

    @PatchMapping("/vehicles/{id}/stock")
    public VehicleResponse updateStock(@PathVariable UUID id, @Valid @RequestBody UpdateStockRequest request) {
        return service.updateStock(id, request);
    }
}
