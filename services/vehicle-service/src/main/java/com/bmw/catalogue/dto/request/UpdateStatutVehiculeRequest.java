package com.bmw.catalogue.dto.request;

import com.bmw.catalogue.enums.StatutVehicule;
import jakarta.validation.constraints.NotNull;

public record UpdateStatutVehiculeRequest(
        @NotNull StatutVehicule status
) {}
