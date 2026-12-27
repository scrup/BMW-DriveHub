package com.bmw.catalogue.controller;

import com.bmw.catalogue.dto.request.*;
import com.bmw.catalogue.dto.response.*;
import com.bmw.catalogue.service.ConcessionService;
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
public class ConcessionController {
    private final ConcessionService service;

    @GetMapping("/dealerships")
    public PaginatedResponse<ConcessionResponse> list(
            @RequestParam(required = false) String city,
            @Valid @ParameterObject @ModelAttribute PageQuery query) {
        return service.list(city, query.page(), query.pageSize(), query.order());
    }

    @GetMapping("/dealerships/{id}")
    public ConcessionResponse getById(@PathVariable UUID id) {
        return service.getById(id);
    }

    @PostMapping("/dealerships")
    public ResponseEntity<ConcessionResponse> create(@Valid @RequestBody ConcessionRequest request) {
        var result = service.create(request);
        return ResponseEntity.created(URI.create("/api/v1/dealerships/" + result.id())).body(result);
    }

    @PutMapping("/dealerships/{id}")
    public ConcessionResponse update(@PathVariable UUID id, @Valid @RequestBody ConcessionRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping("/dealerships/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id) {
        service.delete(id);
    }
}
