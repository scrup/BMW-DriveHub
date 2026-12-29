package com.bmw.catalogue.dto.request;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.HashSet;
import java.util.List;
import java.util.UUID;

public record CompareVehiclesRequest(
        @NotNull @Size(min = 2, max = 3) List<@NotNull UUID> ids
) {
    @JsonIgnore
    @AssertTrue(message = "Les modèles à comparer doivent être distincts")
    public boolean isDistinct() {
        return ids == null || new HashSet<>(ids).size() == ids.size();
    }
}
