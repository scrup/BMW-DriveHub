package com.bmw.maintenance.service;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.bmw.maintenance.client.VehicleCatalogueClient;
import com.bmw.maintenance.client.VehicleCatalogueClientFailure;
import com.bmw.maintenance.client.VehicleCatalogueClient.VehicleSummary;

import feign.FeignException;
import feign.RetryableException;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;

@Service
public class VehicleCatalogueLookupService {

    private final VehicleCatalogueClient client;

    public VehicleCatalogueLookupService(VehicleCatalogueClient client) {
        this.client = client;
    }

    public VehicleSummary requireVehicle(String vehicleId) {
        UUID id;
        try {
            id = UUID.fromString(vehicleId);
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Vehicle ID must be a UUID");
        }

        try {
            VehicleSummary vehicle = client.getVehicle(id);
            if (vehicle == null || vehicle.id() == null || !id.equals(vehicle.id())
                    || vehicle.model() == null || vehicle.model().isBlank()) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_GATEWAY,
                        "Vehicle catalogue returned incomplete vehicle details");
            }
            return vehicle;
        } catch (VehicleCatalogueClientFailure exception) {
            throw mapClientFailure(exception.getCause());
        } catch (FeignException.NotFound exception) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND, "Vehicle does not exist in the catalogue");
        } catch (RetryableException exception) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE, "Vehicle catalogue is unavailable", exception);
        } catch (FeignException exception) {
            if (exception.status() >= 500 || exception.status() == -1) {
                throw new ResponseStatusException(
                        HttpStatus.SERVICE_UNAVAILABLE, "Vehicle catalogue is unavailable", exception);
            }
            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY, "Vehicle catalogue rejected the lookup", exception);
        }
    }

    private ResponseStatusException mapClientFailure(Throwable cause) {
        if (cause instanceof FeignException.NotFound) {
            return new ResponseStatusException(
                    HttpStatus.NOT_FOUND, "Vehicle does not exist in the catalogue", cause);
        }
        if (cause instanceof FeignException exception
                && exception.status() > 0
                && exception.status() < 500) {
            return new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY, "Vehicle catalogue rejected the lookup", cause);
        }
        if (cause instanceof CallNotPermittedException
                || cause instanceof RetryableException
                || cause instanceof FeignException) {
            return new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE, "Vehicle catalogue is unavailable", cause);
        }
        return new ResponseStatusException(
                HttpStatus.SERVICE_UNAVAILABLE, "Vehicle catalogue is unavailable", cause);
    }
}
