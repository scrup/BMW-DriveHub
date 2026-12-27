package com.bmw.catalogue.dto.response;

import com.bmw.catalogue.dto.BodyStyle;
import com.bmw.catalogue.dto.FuelType;
import com.bmw.catalogue.dto.VehicleStatus;
import com.bmw.catalogue.dto.VehicleSpecifications;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record VehicleResponse(
        UUID id,
        String vin,
        String series,
        String model,
        String trim,
        Integer year,
        BigDecimal price,
        FuelType fuelType,
        BodyStyle bodyStyle,
        VehicleStatus status,
        Integer stockQuantity,
        Integer mileageKm,
        String locationCenter,
        boolean featured,
        @JsonProperty("isNewArrival") boolean isNewArrival,
        String imageUrl,
        String description,
        VehicleSpecifications specifications,
        List<String> galleryUrls,
        Instant createdAt,
        Instant updatedAt
) {
    public VehicleResponse {
        galleryUrls = List.copyOf(galleryUrls);
    }
}
