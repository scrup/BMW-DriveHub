package com.bmw.catalogue.dto.request;

import com.bmw.catalogue.dto.BodyStyle;
import com.bmw.catalogue.dto.FuelType;
import com.bmw.catalogue.dto.VehicleStatus;
import com.bmw.catalogue.dto.VehicleSpecifications;
import com.bmw.catalogue.dto.Vin;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record CreateVehicleRequest(
        @NotNull @Pattern(regexp = Vin.FORMAT) String vin,
        @NotBlank @Size(min = 2, max = 100) String series,
        @NotBlank @Size(min = 2, max = 150) String model,
        @NotBlank @Size(min = 2, max = 150) String trim,
        @NotNull @Min(2015) @Max(2028) Integer year,
        @NotNull @Positive @Digits(integer = 13, fraction = 2) BigDecimal price,
        @NotNull FuelType fuelType,
        @NotNull BodyStyle bodyStyle,
        @NotNull VehicleStatus status,
        @NotNull @PositiveOrZero Integer stockQuantity,
        @NotNull @PositiveOrZero Integer mileageKm,
        @NotBlank @Size(min = 2, max = 150) String locationCenter,
        @NotNull Boolean featured,
        @JsonProperty("isNewArrival") @NotNull Boolean isNewArrival,
        @NotBlank String imageUrl,
        @NotBlank @Size(min = 10) String description,
        @NotNull @Valid VehicleSpecifications specifications
) {
    public CreateVehicleRequest {
        vin = Vin.normalize(vin);
    }
}
