package com.bmw.catalogue.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CaracteristiqueRequest(
        @NotBlank @Size(max = 100) String name,
        @NotBlank @Size(max = 255) String value
) {}
