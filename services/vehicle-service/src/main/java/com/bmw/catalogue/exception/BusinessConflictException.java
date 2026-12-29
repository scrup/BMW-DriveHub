package com.bmw.catalogue.exception;

import lombok.Getter;

@Getter
public class BusinessConflictException extends RuntimeException {
    private final String code;

    public BusinessConflictException(String code, String message) {
        this(code, message, null);
    }

    public BusinessConflictException(String code, String message, Throwable cause) {
        super(message, cause);
        this.code = code;
    }
}
