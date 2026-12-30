package com.bmw.maintenance.config;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

@Component
public class MaintenanceAuthProperties {

    public static final String MODE_ENV = "MAINTENANCE_AUTH_MODE";
    public static final String SECRET_ENV = "MAINTENANCE_PROXY_SECRET";
    public static final int MIN_SECRET_LENGTH = 32;

    public enum Mode {
        JWT,
        PROXY
    }

    private final Mode mode;
    private final byte[] proxySecretDigest;

    public MaintenanceAuthProperties(Environment environment) {
        String rawMode = environment.getProperty(MODE_ENV);
        if (rawMode == null || rawMode.isEmpty()) {
            rawMode = environment.getProperty("maintenance.auth.mode", "jwt");
        }
        this.mode = parseMode(rawMode);

        if (this.mode == Mode.PROXY) {
            String secret = environment.getProperty(SECRET_ENV);
            validateProxySecret(secret);
            this.proxySecretDigest = sha256(secret);
        } else {
            this.proxySecretDigest = null;
        }
    }

    public Mode getMode() {
        return mode;
    }

    public boolean isProxyMode() {
        return mode == Mode.PROXY;
    }

    public byte[] getProxySecretDigest() {
        if (proxySecretDigest == null) {
            return null;
        }
        return proxySecretDigest.clone();
    }

    private static Mode parseMode(String rawMode) {
        if ("jwt".equals(rawMode)) {
            return Mode.JWT;
        }
        if ("proxy".equals(rawMode)) {
            return Mode.PROXY;
        }
        throw new IllegalStateException(
                "Invalid " + MODE_ENV + " configuration: expected 'jwt' or 'proxy'");
    }

    private static void validateProxySecret(String secret) {
        if (secret == null || secret.length() < MIN_SECRET_LENGTH) {
            throw new IllegalStateException(
                    SECRET_ENV + " is missing or shorter than " + MIN_SECRET_LENGTH
                            + " characters for proxy auth mode");
        }
        for (int i = 0; i < secret.length(); i++) {
            char ch = secret.charAt(i);
            if (ch < 0x21 || ch > 0x7E) {
                throw new IllegalStateException(
                        SECRET_ENV + " must contain only printable ASCII characters without spaces");
            }
        }
    }

    public static byte[] sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return digest.digest(value.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 algorithm is unavailable", exception);
        }
    }
}
