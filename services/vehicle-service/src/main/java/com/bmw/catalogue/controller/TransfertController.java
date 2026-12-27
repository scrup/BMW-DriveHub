package com.bmw.catalogue.controller;

import com.bmw.catalogue.dto.request.*;
import com.bmw.catalogue.dto.response.*;
import com.bmw.catalogue.service.TransfertService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.*;
import java.net.URI;
import org.springframework.http.ResponseEntity;
import org.springdoc.core.annotations.ParameterObject;
import com.bmw.catalogue.enums.StatutTransfert;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@Profile("!bootstrap")
@RequiredArgsConstructor
public class TransfertController {
    private final TransfertService service;

    @GetMapping("/transfers")
    public PaginatedResponse<TransfertResponse> list(
            @RequestParam(required = false) StatutTransfert status,
            @Valid @ParameterObject @ModelAttribute PageQuery query) {
        return service.list(status, query.page(), query.pageSize(), query.order());
    }

    @GetMapping("/transfers/{id}")
    public TransfertResponse getById(@PathVariable UUID id) {
        return service.getById(id);
    }

    @PostMapping("/transfers")
    public ResponseEntity<TransfertResponse> create(@Valid @RequestBody CreateTransfertRequest request) {
        var result = service.create(request);
        return ResponseEntity.created(URI.create("/api/v1/transfers/" + result.id())).body(result);
    }

    @PostMapping("/transfers/{id}/ship")
    public TransfertResponse ship(@PathVariable UUID id) {
        return service.ship(id);
    }

    @PostMapping("/transfers/{id}/receive")
    public TransfertResponse receive(@PathVariable UUID id) {
        return service.receive(id);
    }

    @PostMapping("/transfers/{id}/cancel")
    public TransfertResponse cancel(@PathVariable UUID id) {
        return service.cancel(id);
    }
}
