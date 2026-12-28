package com.bmw.maintenance.dto;

import java.time.Instant;

import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.NotNull;

public record ScheduleMaintenanceRequest(
        @NotNull
        @FutureOrPresent
        Instant scheduledDate
) {
}
