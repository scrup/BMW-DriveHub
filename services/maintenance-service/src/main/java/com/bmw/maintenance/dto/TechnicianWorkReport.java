package com.bmw.maintenance.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

public record TechnicianWorkReport(
        @Size(max = 1500) String diagnosis,
        @Size(max = 1500) String observations,
        @Size(max = 1500) String repairs,
        @Size(max = 1500) String parts,
        @Min(0) Integer laborMinutes,
        @Size(max = 1500) String problems
) {
}
