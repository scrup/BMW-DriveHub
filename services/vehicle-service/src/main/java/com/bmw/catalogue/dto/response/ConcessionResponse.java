package com.bmw.catalogue.dto.response;

import java.util.UUID;

public record ConcessionResponse(
        UUID id,
        String name,
        String address,
        String city,
        String phone
) {}
