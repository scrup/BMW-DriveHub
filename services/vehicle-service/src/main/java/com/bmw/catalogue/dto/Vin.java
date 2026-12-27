package com.bmw.catalogue.dto;

import java.util.Locale;

public final class Vin {
    public static final String FORMAT = "[A-HJ-NPR-Z0-9]{17}";

    private Vin() {}

    public static String normalize(String value) {
        return value == null ? null : value.strip().toUpperCase(Locale.ROOT);
    }
}
