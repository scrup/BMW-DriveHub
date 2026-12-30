package com.bmw.maintenance.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;

import com.bmw.maintenance.dto.MaintenanceCreateRequest;
import com.bmw.maintenance.dto.MaintenanceResponse;
import com.bmw.maintenance.entity.MaintenancePriority;
import com.bmw.maintenance.entity.MaintenanceRequest;
import com.bmw.maintenance.entity.MaintenanceType;
import com.bmw.maintenance.mapper.MaintenanceMapper;
import com.bmw.maintenance.service.MaintenanceService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

@ExtendWith(MockitoExtension.class)
class MaintenanceControllerTest {

    @Mock
    private MaintenanceService service;

    private MaintenanceController controller;

    @BeforeEach
    void setUp() {
        controller = new MaintenanceController(service, new MaintenanceMapper());
    }

    @Test
    void adminFindAllReturnsAllRequests() {
        when(service.findAll()).thenReturn(List.of(request("request-1", "client-1")));

        List<MaintenanceResponse> responses = controller.findAll();

        assertEquals(List.of("request-1"),
                responses.stream().map(MaintenanceResponse::id).toList());
        verify(service).findAll();
    }

    @Test
    void customerMyRequestsWorksWithJwtAndProxyPrincipals() {
        when(service.findByClient("customer-sub"))
                .thenReturn(List.of(request("request-1", "customer-sub")));

        Authentication jwtAuth = new JwtAuthenticationToken(
                jwt("customer-sub"),
                List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER")));
        Authentication proxyAuth = new UsernamePasswordAuthenticationToken(
                "customer-sub",
                null,
                List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER")));

        assertEquals("customer-sub", controller.findMyRequests(jwtAuth).get(0).clientId());
        assertEquals("customer-sub", controller.findMyRequests(proxyAuth).get(0).clientId());
    }

    @Test
    void customerCreateRejectsDifferentClientId() {
        MaintenanceCreateRequest payload = new MaintenanceCreateRequest(
                "11111111-1111-1111-1111-111111111111",
                "Oil change",
                MaintenanceType.PREVENTIVE,
                MaintenancePriority.MEDIUM,
                "other-client");
        Authentication customer = new TestingAuthenticationToken(
                "customer-sub", null, "ROLE_CUSTOMER");
        customer.setAuthenticated(true);

        assertThrows(AccessDeniedException.class, () -> controller.create(payload, customer));
        verifyNoInteractions(service);
    }

    @Test
    void adminCreateAllowsTargetClientId() {
        MaintenanceCreateRequest payload = new MaintenanceCreateRequest(
                "11111111-1111-1111-1111-111111111111",
                "Brake check",
                MaintenanceType.INSPECTION,
                MaintenancePriority.HIGH,
                "target-client");
        Authentication admin = new UsernamePasswordAuthenticationToken(
                "admin-sub",
                null,
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));
        when(service.create(payload, "target-client"))
                .thenReturn(request("req-2", "target-client"));

        ResponseEntity<MaintenanceResponse> response = controller.create(payload, admin);

        assertEquals(HttpStatus.CREATED, response.getStatusCode());
        assertEquals("target-client", response.getBody().clientId());
    }

    private MaintenanceRequest request(String id, String clientId) {
        MaintenanceRequest request = new MaintenanceRequest();
        request.setId(id);
        request.setClientId(clientId);
        return request;
    }

    private Jwt jwt(String subject) {
        return Jwt.withTokenValue("test-token")
                .header("alg", "none")
                .subject(subject)
                .build();
    }
}
