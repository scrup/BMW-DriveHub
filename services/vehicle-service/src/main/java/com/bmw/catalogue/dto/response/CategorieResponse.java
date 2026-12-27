package com.bmw.catalogue.dto.response;

import java.util.UUID;

public record CategorieResponse(
        UUID id,
        String name,
        String description
) {}
