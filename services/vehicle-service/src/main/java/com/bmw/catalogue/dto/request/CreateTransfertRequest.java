package com.bmw.catalogue.dto.request;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record CreateTransfertRequest(
        @NotNull UUID instanceId,
        @NotNull UUID originId,
        @NotNull UUID destinationId
) {
    @AssertTrue(message = "Les concessions de départ et d'arrivée doivent être différentes")
    @JsonIgnore
    public boolean isRouteValid() {
        return originId == null || !originId.equals(destinationId);
    }
}
