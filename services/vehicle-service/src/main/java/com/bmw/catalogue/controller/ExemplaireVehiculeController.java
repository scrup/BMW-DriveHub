package com.bmw.catalogue.controller;

import com.bmw.catalogue.dto.request.*;
import com.bmw.catalogue.dto.response.*;
import com.bmw.catalogue.service.ExemplaireVehiculeService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.*;
import java.net.URI;
import org.springframework.http.ResponseEntity;
import org.springdoc.core.annotations.ParameterObject;
import com.bmw.catalogue.enums.StatutVehicule;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@Profile("!bootstrap")
@RequiredArgsConstructor
public class ExemplaireVehiculeController {
    private final ExemplaireVehiculeService service;

    @GetMapping("/instances")
    public PaginatedResponse<ExemplaireResponse> list(@Valid @ParameterObject @ModelAttribute PageQuery query) {
        return service.list(query.page(), query.pageSize(), query.order());
    }

    @GetMapping("/instances/{id}")
    public ExemplaireResponse getById(@PathVariable UUID id) {
        return service.getById(id);
    }

    @PostMapping("/instances")
    public ResponseEntity<ExemplaireResponse> create(@Valid @RequestBody CreateExemplaireRequest request) {
        var result = service.create(request);
        return ResponseEntity.created(URI.create("/api/v1/instances/" + result.id())).body(result);
    }

    @PutMapping("/instances/{id}")
    public ExemplaireResponse update(@PathVariable UUID id, @Valid @RequestBody UpdateExemplaireRequest request) {
        return service.update(id, request);
    }

    @GetMapping("/models/{modelId}/instances")
    public PaginatedResponse<ExemplaireResponse> listByModel(
            @PathVariable UUID modelId,
            @RequestParam(required = false) StatutVehicule status,
            @Valid @ParameterObject @ModelAttribute PageQuery query) {
        return service.listByModel(modelId, status, query.page(), query.pageSize(), query.order());
    }

    @GetMapping("/instances/vin/{vin}")
    public ExemplaireResponse getByVin(@PathVariable String vin) {
        return service.getByVin(vin);
    }

    @PatchMapping("/instances/{id}/status")
    public ExemplaireResponse updateStatus(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateStatutVehiculeRequest request) {
        return service.updateStatus(id, request);
    }
}
