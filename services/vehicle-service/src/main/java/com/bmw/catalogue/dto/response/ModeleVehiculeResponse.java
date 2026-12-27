package com.bmw.catalogue.dto.response;

import com.bmw.catalogue.dto.FuelType;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ModeleVehiculeResponse(
        UUID id,
        CategorieResponse category,
        String model,
        String engine,
        FuelType fuelType,
        int horsepower,
        BigDecimal price,
        int year,
        String description,
        String series,
        String trim,
        String imageUrl,
        List<String> galleryUrls,
        boolean featured,
        @JsonProperty("isNewArrival") boolean isNewArrival,
        boolean active,
        Instant createdAt,
        Instant updatedAt
) {
    public ModeleVehiculeResponse {
        galleryUrls = List.copyOf(galleryUrls);
    }
}
