package com.bmw.catalogue.dto.response;

import com.bmw.catalogue.enums.StatutTransfert;

import java.time.Instant;
import java.util.UUID;

public record TransfertResponse(
        UUID id,
        UUID instanceId,
        UUID originId,
        UUID destinationId,
        Instant requestedAt,
        Instant shippedAt,
        Instant receivedAt,
        StatutTransfert status
) {}
