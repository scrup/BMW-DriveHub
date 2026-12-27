package com.bmw.catalogue.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

public record UpdateStockRequest(
        @NotNull @PositiveOrZero Integer stockQuantity
) {}
