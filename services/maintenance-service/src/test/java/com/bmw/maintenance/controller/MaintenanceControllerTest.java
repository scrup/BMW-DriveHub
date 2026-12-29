package com.bmw.maintenance.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import com.bmw.maintenance.dto.MaintenanceResponse;
import com.bmw.maintenance.entity.MaintenanceRequest;
import com.bmw.maintenance.mapper.MaintenanceMapper;
import com.bmw.maintenance.service.MaintenanceService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;

@ExtendWith(MockitoExtension.class)
class MaintenanceControllerTest {

    @Mock
    private MaintenanceService service;

    private MaintenanceController controller;

    @BeforeEach
    void setUp() {
        controller = new MaintenanceController(service, new MaintenanceMapper());
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void adminFindAllReturnsAllRequests() {
        when(service.findAll()).thenReturn(List.of(request("request-1")));
        SecurityContextHolder.getContext().setAuthentication(
                new TestingAuthenticationToken("admin", null, "ROLE_ADMIN"));

        List<MaintenanceResponse> responses = controller.findAll(jwt("admin"));

        assertEquals(List.of("request-1"),
                responses.stream().map(MaintenanceResponse::id).toList());
        verify(service).findAll();
        verify(service, never()).findByTechnician(anyString());
    }

    @Test
    void technicianFindAllReturnsOnlyAssignedRequests() {
        when(service.findByTechnician("technician-1"))
                .thenReturn(List.of(request("assigned-request")));
        SecurityContextHolder.getContext().setAuthentication(
                new TestingAuthenticationToken(
                        "technician-1", null, "ROLE_TECHNICIEN"));

        List<MaintenanceResponse> responses = controller.findAll(jwt("technician-1"));

        assertEquals(List.of("assigned-request"),
                responses.stream().map(MaintenanceResponse::id).toList());
        verify(service).findByTechnician("technician-1");
        verify(service, never()).findAll();
    }

    private MaintenanceRequest request(String id) {
        MaintenanceRequest request = new MaintenanceRequest();
        request.setId(id);
        return request;
    }

    private Jwt jwt(String subject) {
        return Jwt.withTokenValue("test-token")
                .header("alg", "none")
                .subject(subject)
                .build();
    }
}
