package com.bmw.catalogue.controller;

import com.bmw.catalogue.dto.request.*;
import com.bmw.catalogue.dto.response.*;
import com.bmw.catalogue.service.CategorieService;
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
public class CategorieController {
    private final CategorieService service;

    @GetMapping("/categories")
    public PaginatedResponse<CategorieResponse> list(@Valid @ParameterObject @ModelAttribute PageQuery query) {
        return service.list(query.page(), query.pageSize(), query.order());
    }

    @GetMapping("/categories/{id}")
    public CategorieResponse getById(@PathVariable UUID id) {
        return service.getById(id);
    }

    @PostMapping("/categories")
    public ResponseEntity<CategorieResponse> create(@Valid @RequestBody CategorieRequest request) {
        var result = service.create(request);
        return ResponseEntity.created(URI.create("/api/v1/categories/" + result.id())).body(result);
    }

    @PutMapping("/categories/{id}")
    public CategorieResponse update(@PathVariable UUID id, @Valid @RequestBody CategorieRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping("/categories/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id) {
        service.delete(id);
    }
}
