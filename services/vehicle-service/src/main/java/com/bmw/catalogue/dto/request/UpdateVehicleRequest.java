package com.bmw.catalogue.dto.request;

import com.bmw.catalogue.dto.BodyStyle;
import com.bmw.catalogue.dto.FuelType;
import com.bmw.catalogue.dto.VehicleStatus;
import com.bmw.catalogue.dto.VehicleSpecifications;
import com.bmw.catalogue.dto.Vin;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record UpdateVehicleRequest(
        @Pattern(regexp = Vin.FORMAT) String vin,
        @Pattern(regexp = "(?s).*\\S.*") @Size(min = 2, max = 100) String series,
        @Pattern(regexp = "(?s).*\\S.*") @Size(min = 2, max = 150) String model,
        @Pattern(regexp = "(?s).*\\S.*") @Size(min = 2, max = 150) String trim,
        @Min(2015) @Max(2028) Integer year,
        @Positive @Digits(integer = 13, fraction = 2) BigDecimal price,
        FuelType fuelType,
        BodyStyle bodyStyle,
        VehicleStatus status,
        @PositiveOrZero Integer stockQuantity,
        @PositiveOrZero Integer mileageKm,
        @Pattern(regexp = "(?s).*\\S.*") @Size(min = 2, max = 150) String locationCenter,
        Boolean featured,
        @JsonProperty("isNewArrival") Boolean isNewArrival,
        @Pattern(regexp = "(?s).*\\S.*") String imageUrl,
        @Pattern(regexp = "(?s).*\\S.*") @Size(min = 10) String description,
        @Valid VehicleSpecifications specifications
) {
    public UpdateVehicleRequest {
        vin = Vin.normalize(vin);
    }

    @JsonIgnore
    @AssertTrue(message = "Au moins un champ doit être renseigné")
    public boolean isNonEmpty() {
        return vin != null || series != null || model != null ||
                trim != null || year != null || price != null ||
                fuelType != null || bodyStyle != null || status != null ||
                stockQuantity != null || mileageKm != null || locationCenter != null ||
                featured != null || isNewArrival != null || imageUrl != null ||
                description != null || specifications != null;
    }
}
