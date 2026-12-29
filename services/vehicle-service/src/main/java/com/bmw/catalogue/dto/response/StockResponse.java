package com.bmw.catalogue.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.Instant;
import java.util.UUID;

public record StockResponse(
        UUID id,
        UUID modelId,
        UUID dealershipId,
        int stockQuantity,
        int alertThreshold,
        Instant updatedAt
) {
    @JsonProperty("lowStock")
    public boolean lowStock() {
        return stockQuantity <= alertThreshold;
    }
}
