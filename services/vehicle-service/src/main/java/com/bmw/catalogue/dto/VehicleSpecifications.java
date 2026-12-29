package com.bmw.catalogue.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record VehicleSpecifications(
        @NotBlank @Size(min = 2, max = 150) String engine,
        @NotNull @Positive Integer horsepower,
        @NotNull @Positive Integer torqueNm,
        @NotBlank @Size(min = 2, max = 255) String acceleration0To100,
        @NotNull @Positive Integer topSpeedKmh,
        @NotBlank @Size(min = 2, max = 255) String transmission,
        @NotBlank @Size(min = 2, max = 255) String drivetrain,
        @NotBlank @Size(min = 2, max = 255) String rangeOrConsumption,
        @NotBlank @Size(min = 2, max = 100) String exteriorColor,
        @NotBlank @Size(min = 2, max = 255) String interiorTrim
) {}
