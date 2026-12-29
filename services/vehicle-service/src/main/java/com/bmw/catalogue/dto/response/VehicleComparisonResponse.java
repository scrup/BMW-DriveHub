package com.bmw.catalogue.dto.response;

import java.util.List;

public record VehicleComparisonResponse(
        ModeleVehiculeResponse model,
        List<CaracteristiqueResponse> characteristics
) {
    public VehicleComparisonResponse {
        characteristics = List.copyOf(characteristics);
    }
}
