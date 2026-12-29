package com.bmw.catalogue.dto.request;

import com.bmw.catalogue.dto.VehicleStatus;
import jakarta.validation.constraints.NotNull;

public record UpdateAvailabilityRequest(
        @NotNull VehicleStatus status
) {}
