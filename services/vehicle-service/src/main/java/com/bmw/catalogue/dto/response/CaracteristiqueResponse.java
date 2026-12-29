package com.bmw.catalogue.dto.response;

import java.util.UUID;

public record CaracteristiqueResponse(
        UUID id,
        UUID modelId,
        String name,
        String value
) {}
