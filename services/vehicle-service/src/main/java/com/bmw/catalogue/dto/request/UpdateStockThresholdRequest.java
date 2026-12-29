package com.bmw.catalogue.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

public record UpdateStockThresholdRequest(
        @NotNull @PositiveOrZero Integer alertThreshold
) {}
