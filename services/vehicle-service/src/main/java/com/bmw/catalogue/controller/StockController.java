package com.bmw.catalogue.controller;

import com.bmw.catalogue.dto.request.*;
import com.bmw.catalogue.dto.response.*;
import com.bmw.catalogue.service.StockService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.*;
import org.springdoc.core.annotations.ParameterObject;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@Profile("!bootstrap")
@RequiredArgsConstructor
public class StockController {
    private final StockService service;

    @GetMapping("/stocks")
    public PaginatedResponse<StockResponse> list(@Valid @ParameterObject @ModelAttribute PageQuery query) {
        return service.list(query.page(), query.pageSize(), query.order());
    }

    @GetMapping("/stocks/{id}")
    public StockResponse getById(@PathVariable UUID id) {
        return service.getById(id);
    }

    @GetMapping("/models/{modelId}/stocks")
    public PaginatedResponse<StockResponse> listByModel(
            @PathVariable UUID modelId,
            @Valid @ParameterObject @ModelAttribute PageQuery query) {
        return service.listByModel(modelId, query.page(), query.pageSize(), query.order());
    }

    @GetMapping("/dealerships/{dealershipId}/stocks")
    public PaginatedResponse<StockResponse> listByDealership(
            @PathVariable UUID dealershipId,
            @Valid @ParameterObject @ModelAttribute PageQuery query) {
        return service.listByDealership(dealershipId, query.page(), query.pageSize(), query.order());
    }

    @GetMapping("/stocks/low")
    public PaginatedResponse<StockResponse> listLowStocks(
            @Valid @ParameterObject @ModelAttribute PageQuery query) {
        return service.listLowStocks(query.page(), query.pageSize(), query.order());
    }

    @PatchMapping("/stocks/{id}/threshold")
    public StockResponse updateThreshold(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateStockThresholdRequest request) {
        return service.updateThreshold(id, request);
    }

    @PostMapping("/models/{modelId}/dealerships/{dealershipId}/stocks/synchronize")
    public StockResponse synchronize(@PathVariable UUID modelId, @PathVariable UUID dealershipId) {
        return service.synchronize(modelId, dealershipId);
    }
}
