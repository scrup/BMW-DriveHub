package com.bmw.catalogue.dto.request;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

import java.math.BigDecimal;
import java.util.UUID;

public record VehicleFilterRequest(
        @Size(max = 255) String search,
        @PositiveOrZero BigDecimal minPrice,
        @PositiveOrZero BigDecimal maxPrice,
        @Positive Integer year,
        @Pattern(regexp = "ALL|PETROL|DIESEL|HYBRID|ELECTRIC") String fuelType,
        @Pattern(regexp = "ALL|AVAILABLE|RESERVED|IN_MAINTENANCE|SOLD") String status,
        @Pattern(regexp = "ALL|SEDAN|SUV|COUPE|TOURING|GRAN_COUPE") String bodyStyle,
        @Pattern(regexp = "price_asc|price_desc|year_desc|model_asc") String sortBy,
        @Positive Integer page,
        @Positive @Max(100) Integer pageSize,
        UUID categoryId,
        UUID dealershipId,
        @PositiveOrZero Integer minPower,
        @PositiveOrZero Integer maxPower,
        Boolean available
) {
    public VehicleFilterRequest {
        if (maxPrice != null && maxPrice.signum() == 0) maxPrice = null;
        page = page == null ? 1 : page;
        pageSize = pageSize == null ? 10 : pageSize;
    }

    @JsonIgnore
    @AssertTrue(message = "Le prix minimum dépasse le maximum")
    public boolean isPriceRangeValid() {
        return minPrice == null || maxPrice == null || minPrice.compareTo(maxPrice) <= 0;
    }

    @JsonIgnore
    @AssertTrue(message = "La puissance minimum dépasse le maximum")
    public boolean isPowerRangeValid() {
        return minPower == null || maxPower == null || minPower <= maxPower;
    }
}
