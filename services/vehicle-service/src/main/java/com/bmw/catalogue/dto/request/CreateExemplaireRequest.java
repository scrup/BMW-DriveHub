package com.bmw.catalogue.dto.request;

import com.bmw.catalogue.dto.Vin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record CreateExemplaireRequest(
        @NotNull UUID modelId,
        @NotNull UUID dealershipId,
        @NotNull @Pattern(regexp = Vin.FORMAT) String vin,
        @NotBlank @Size(max = 100) String exteriorColor,
        @NotNull @PositiveOrZero Integer mileageKm
) {
    public CreateExemplaireRequest {
        vin = Vin.normalize(vin);
    }
}
