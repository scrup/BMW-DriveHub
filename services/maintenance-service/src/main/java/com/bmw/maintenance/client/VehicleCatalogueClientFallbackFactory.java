package com.bmw.maintenance.client;

import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

@Component
public class VehicleCatalogueClientFallbackFactory
        implements FallbackFactory<VehicleCatalogueClient> {

    @Override
    public VehicleCatalogueClient create(Throwable cause) {
        return id -> {
            throw new VehicleCatalogueClientFailure(cause);
        };
    }
}
