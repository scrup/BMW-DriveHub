package com.bmw.catalogue.dto.request;

import jakarta.validation.constraints.NotNull;

public record UpdateActivationRequest(
        @NotNull Boolean active
) {}
