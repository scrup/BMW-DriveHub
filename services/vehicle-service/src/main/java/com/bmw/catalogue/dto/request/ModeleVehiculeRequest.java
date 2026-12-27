package com.bmw.catalogue.dto.request;

import com.bmw.catalogue.dto.FuelType;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record ModeleVehiculeRequest(
        @NotNull UUID categoryId,
        @NotBlank @Size(max = 150) String model,
        @NotBlank @Size(max = 150) String engine,
        @NotNull FuelType fuelType,
        @NotNull @Positive Integer horsepower,
        @NotNull @Positive @Digits(integer = 13, fraction = 2) BigDecimal price,
        @NotNull @Positive Integer year,
        String description,
        @Size(max = 100) String series,
        @Size(max = 150) String trim,
        String imageUrl,
        List<@NotBlank String> galleryUrls,
        @NotNull Boolean featured,
        @JsonProperty("isNewArrival") @NotNull Boolean isNewArrival
) {}
