package com.bmw.maintenance.client;

public class VehicleCatalogueClientFailure extends RuntimeException {
    public VehicleCatalogueClientFailure(Throwable cause) {
        super("Vehicle catalogue request failed", cause);
    }
}
