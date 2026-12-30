package com.bmw.maintenance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.Test;

import com.bmw.maintenance.dto.TechnicianWorkReport;
import com.bmw.maintenance.entity.MaintenanceRequest;
import com.bmw.maintenance.mapper.MaintenanceMapper;
import jakarta.validation.Validation;

class TechnicianWorkReportTest {
    @Test
    void mapsTechnicalDetailsToResponse() {
        var report = new TechnicianWorkReport("Brake wear", "Uneven pads", "Replaced pads", "Pad kit", 75, "");
        var request = new MaintenanceRequest();
        request.setWorkReport(report);
        assertEquals(report, new MaintenanceMapper().toResponse(request).workReport());
    }

    @Test
    void rejectsNegativeLaborTime() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var report = new TechnicianWorkReport("Brake wear", "", "", "", -1, "");
            assertFalse(factory.getValidator().validate(report).isEmpty());
        }
    }
}
