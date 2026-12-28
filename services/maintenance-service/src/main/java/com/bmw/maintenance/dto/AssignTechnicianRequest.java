package com.bmw.maintenance.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AssignTechnicianRequest(
        @NotBlank
        @Size(max = 100)
        String technicianId
) {
}
