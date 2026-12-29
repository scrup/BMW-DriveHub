package com.bmw.drivehub.contracts;

import java.util.List;
import java.util.UUID;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.*;

@FeignClient(name = "vehicle-catalogue-service")
public interface VehicleClient {
    record Vehicle(UUID id, String model, String status, int stockQuantity) {}
    record Stock(UUID modelId, UUID dealershipId, int stockQuantity, int alertThreshold) {}
    record Page<T>(List<T> items, long total, int page, int pageSize, int totalPages) {}

    @GetMapping("/api/v1/vehicles/{id}")
    Vehicle vehicle(@PathVariable("id") UUID modelId);

    @GetMapping("/api/v1/models/{id}/stocks")
    Page<Stock> stocks(@PathVariable("id") UUID modelId, @RequestParam("page") int page,
                       @RequestParam("pageSize") int size);
}
