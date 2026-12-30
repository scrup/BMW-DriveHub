package com.bmw.maintenance.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import com.bmw.maintenance.client.VehicleCatalogueClient;
import com.bmw.maintenance.client.VehicleCatalogueClientFailure;
import com.bmw.maintenance.client.VehicleCatalogueClient.VehicleSummary;

import feign.FeignException;
import feign.Request;
import feign.Response;

class VehicleCatalogueLookupServiceTest {

    private final VehicleCatalogueClient client = mock(VehicleCatalogueClient.class);
    private final VehicleCatalogueLookupService lookup =
            new VehicleCatalogueLookupService(client);
    private final UUID vehicleId = UUID.randomUUID();

    @Test
    void rejectsNonUuidVehicleIdsWithoutCallingVehicleService() {
        assertThatThrownBy(() -> lookup.requireVehicle("not-a-uuid"))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("400 BAD_REQUEST");

        verifyNoInteractions(client);
    }

    @Test
    void returnsVehicleDiscoveredThroughFeignClient() {
        VehicleSummary vehicle = new VehicleSummary(vehicleId, "VIN-1", "BMW X5");
        when(client.getVehicle(vehicleId)).thenReturn(vehicle);

        assertThat(lookup.requireVehicle(vehicleId.toString())).isEqualTo(vehicle);

        verify(client).getVehicle(vehicleId);
    }

    @Test
    void rejectsCatalogueResponsesWithoutTheExpectedIdOrModel() {
        when(client.getVehicle(vehicleId))
                .thenReturn(new VehicleSummary(vehicleId, "VIN-1", " "));

        assertThatThrownBy(() -> lookup.requireVehicle(vehicleId.toString()))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("502 BAD_GATEWAY")
                .hasMessageContaining("incomplete vehicle details");
    }

    @Test
    void mapsMissingVehicleToNotFound() {
        when(client.getVehicle(vehicleId)).thenThrow(feignException(404));

        assertThatThrownBy(() -> lookup.requireVehicle(vehicleId.toString()))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("404 NOT_FOUND");
    }

    @Test
    void mapsUnavailableVehicleServiceToServiceUnavailable() {
        when(client.getVehicle(vehicleId)).thenThrow(feignException(503));

        assertThatThrownBy(() -> lookup.requireVehicle(vehicleId.toString()))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("503 SERVICE_UNAVAILABLE");
    }

    @Test
    void mapsOpenCircuitOrFallbackFailureToServiceUnavailable() {
        when(client.getVehicle(vehicleId))
                .thenThrow(new VehicleCatalogueClientFailure(
                        new IllegalStateException("catalogue circuit is open")));

        assertThatThrownBy(() -> lookup.requireVehicle(vehicleId.toString()))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("503 SERVICE_UNAVAILABLE");
    }

    @Test
    void mapsOtherVehicleServiceRejectionsToBadGateway() {
        when(client.getVehicle(vehicleId)).thenThrow(feignException(400));

        assertThatThrownBy(() -> lookup.requireVehicle(vehicleId.toString()))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("502 BAD_GATEWAY");
    }

    private FeignException feignException(int status) {
        Request request = Request.create(
                Request.HttpMethod.GET,
                "/api/v1/vehicles/" + vehicleId,
                Map.of(),
                null,
                StandardCharsets.UTF_8,
                null);
        return FeignException.errorStatus(
                "VehicleCatalogueClient#getVehicle",
                Response.builder().status(status).request(request).build());
    }
}
