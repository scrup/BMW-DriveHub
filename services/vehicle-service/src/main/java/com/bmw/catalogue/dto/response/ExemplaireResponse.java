package com.bmw.catalogue.dto.response;

import com.bmw.catalogue.enums.StatutVehicule;

import java.util.UUID;

public record ExemplaireResponse(
        UUID id,
        UUID modelId,
        UUID dealershipId,
        String vin,
        String exteriorColor,
        int mileageKm,
        StatutVehicule status
) {}
