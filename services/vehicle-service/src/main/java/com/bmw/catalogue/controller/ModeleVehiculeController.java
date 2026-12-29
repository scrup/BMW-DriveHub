package com.bmw.catalogue.controller;

import com.bmw.catalogue.dto.request.*;
import com.bmw.catalogue.dto.response.*;
import com.bmw.catalogue.service.ModeleVehiculeService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.*;
import java.net.URI;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springdoc.core.annotations.ParameterObject;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@Profile("!bootstrap")
@RequiredArgsConstructor
public class ModeleVehiculeController {
    private final ModeleVehiculeService service;

    @GetMapping("/models")
    public PaginatedResponse<ModeleVehiculeResponse> list(
            @RequestParam(required = false) Boolean active,
            @Valid @ParameterObject @ModelAttribute PageQuery query) {
        return service.list(active, query.page(), query.pageSize(), query.order());
    }

    @GetMapping("/models/active")
    public PaginatedResponse<ModeleVehiculeResponse> listActive(
            @Valid @ParameterObject @ModelAttribute PageQuery query) {
        return service.listActive(query.page(), query.pageSize(), query.order());
    }

    @GetMapping("/models/active/{id}")
    public ModeleVehiculeResponse getActiveById(@PathVariable UUID id) {
        return service.getActiveById(id);
    }

    @PatchMapping("/models/{id}/activation")
    public ModeleVehiculeResponse updateActivation(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateActivationRequest request) {
        return service.updateActivation(id, request);
    }

    @GetMapping("/models/{id}")
    public ModeleVehiculeResponse getById(@PathVariable UUID id) {
        return service.getById(id);
    }

    @PostMapping("/models")
    public ResponseEntity<ModeleVehiculeResponse> create(@Valid @RequestBody ModeleVehiculeRequest request) {
        var result = service.create(request);
        return ResponseEntity.created(URI.create("/api/v1/models/" + result.id())).body(result);
    }

    @PutMapping("/models/{id}")
    public ModeleVehiculeResponse update(
            @PathVariable UUID id,
            @Valid @RequestBody ModeleVehiculeRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping("/models/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deactivate(@PathVariable UUID id) {
        service.deactivate(id);
    }
}
