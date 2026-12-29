package com.bmw.maintenance.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CompleteMaintenanceRequest(
        @NotNull
        @DecimalMin("0.00")
        BigDecimal cost,

        @NotBlank
        @Size(max = 2000)
        String technicianReport
) {
}
