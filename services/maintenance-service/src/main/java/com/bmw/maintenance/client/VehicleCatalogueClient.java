package com.bmw.maintenance.client;

import java.util.UUID;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(
        name = "vehicle-catalogue-service",
        url = "${VEHICLE_CATALOGUE_BASE_URL:}",
        path = "/api/v1/vehicles",
        fallbackFactory = VehicleCatalogueClientFallbackFactory.class)
public interface VehicleCatalogueClient {

    @GetMapping("/{id}")
    VehicleSummary getVehicle(@PathVariable UUID id);

    record VehicleSummary(UUID id, String vin, String model) {
    }
}
