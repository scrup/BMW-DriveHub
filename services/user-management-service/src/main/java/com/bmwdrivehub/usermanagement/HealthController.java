package com.bmwdrivehub.usermanagement;

import java.util.Map;
import com.bmwdrivehub.usermanagement.config.KeycloakAdminProperties;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class HealthController {

    private final KeycloakAdminProperties properties;

    public HealthController(KeycloakAdminProperties properties) {
        this.properties = properties;
    }

    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("status", properties.configured() ? "ok" : "NOT_CONFIGURED");
    }
}
