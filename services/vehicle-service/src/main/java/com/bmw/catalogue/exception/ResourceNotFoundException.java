package com.bmw.catalogue.exception;

import java.util.UUID;

public class ResourceNotFoundException extends RuntimeException {
    public ResourceNotFoundException(String resource, UUID id) {
        this(resource, id.toString());
    }

    public ResourceNotFoundException(String resource, String key) {
        super(resource + " introuvable (" + key + ")");
    }
}
