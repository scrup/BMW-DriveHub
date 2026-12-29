package com.bmw.catalogue.controller;

import com.bmw.catalogue.dto.request.*;
import com.bmw.catalogue.dto.response.*;
import com.bmw.catalogue.service.CaracteristiqueService;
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
public class CaracteristiqueController {
    private final CaracteristiqueService service;

    @GetMapping("/models/{modelId}/characteristics")
    public PaginatedResponse<CaracteristiqueResponse> listByModel(
            @PathVariable UUID modelId,
            @Valid @ParameterObject @ModelAttribute PageQuery query) {
        return service.listByModel(modelId, query.page(), query.pageSize(), query.order());
    }

    @GetMapping("/characteristics/{id}")
    public CaracteristiqueResponse getById(@PathVariable UUID id) {
        return service.getById(id);
    }

    @PostMapping("/models/{modelId}/characteristics")
    public ResponseEntity<CaracteristiqueResponse> create(
            @PathVariable UUID modelId,
            @Valid @RequestBody CaracteristiqueRequest request) {
        var result = service.create(modelId, request);
        return ResponseEntity.created(URI.create("/api/v1/characteristics/" + result.id())).body(result);
    }

    @PutMapping("/characteristics/{id}")
    public CaracteristiqueResponse update(
            @PathVariable UUID id,
            @Valid @RequestBody CaracteristiqueRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping("/characteristics/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id) {
        service.delete(id);
    }
}
