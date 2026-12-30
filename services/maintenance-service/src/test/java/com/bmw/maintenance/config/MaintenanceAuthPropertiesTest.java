package com.bmw.maintenance.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.security.MessageDigest;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class MaintenanceAuthPropertiesTest {

    private static final String VALID_TEST_SECRET =
            "test-only-proxy-secret-0123456789abcdef0123456789abcdef0123456789";

    @Test
    void defaultsToJwtModeWithoutSecret() {
        MaintenanceAuthProperties props = new MaintenanceAuthProperties(new MockEnvironment());

        assertThat(props.getMode()).isEqualTo(MaintenanceAuthProperties.Mode.JWT);
        assertThat(props.isProxyMode()).isFalse();
        assertThat(props.getProxySecretDigest()).isNull();
    }

    @Test
    void acceptsExplicitJwtModeWithoutSecret() {
        MockEnvironment env = new MockEnvironment()
                .withProperty("MAINTENANCE_AUTH_MODE", "jwt");

        MaintenanceAuthProperties props = new MaintenanceAuthProperties(env);

        assertThat(props.isProxyMode()).isFalse();
    }

    @Test
    void rejectsUnknownMode() {
        MockEnvironment env = new MockEnvironment()
                .withProperty("MAINTENANCE_AUTH_MODE", "basic");

        assertThatThrownBy(() -> new MaintenanceAuthProperties(env))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("MAINTENANCE_AUTH_MODE");
    }

    @Test
    void acceptsValidProxySecretAndStoresOnlyDigest() {
        MockEnvironment env = new MockEnvironment()
                .withProperty("MAINTENANCE_AUTH_MODE", "proxy")
                .withProperty("MAINTENANCE_PROXY_SECRET", VALID_TEST_SECRET);

        MaintenanceAuthProperties props = new MaintenanceAuthProperties(env);

        assertThat(props.isProxyMode()).isTrue();
        assertThat(MessageDigest.isEqual(
                props.getProxySecretDigest(),
                MaintenanceAuthProperties.sha256(VALID_TEST_SECRET))).isTrue();
    }

    @Test
    void rejectsMissingSecretInProxyMode() {
        MockEnvironment env = new MockEnvironment()
                .withProperty("MAINTENANCE_AUTH_MODE", "proxy");

        assertThatThrownBy(() -> new MaintenanceAuthProperties(env))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("MAINTENANCE_PROXY_SECRET");
    }

    @Test
    void rejectsShortSecretInProxyModeWithoutLeakingValue() {
        String shortSecret = "short-test-secret-12345";
        MockEnvironment env = new MockEnvironment()
                .withProperty("MAINTENANCE_AUTH_MODE", "proxy")
                .withProperty("MAINTENANCE_PROXY_SECRET", shortSecret);

        assertThatThrownBy(() -> new MaintenanceAuthProperties(env))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageNotContaining(shortSecret);
    }

    @Test
    void rejectsSecretContainingSpacesInProxyModeWithoutLeakingValue() {
        String spacedSecret = "test-only proxy secret 0123456789abcdef0123456789abcdef";
        MockEnvironment env = new MockEnvironment()
                .withProperty("MAINTENANCE_AUTH_MODE", "proxy")
                .withProperty("MAINTENANCE_PROXY_SECRET", spacedSecret);

        assertThatThrownBy(() -> new MaintenanceAuthProperties(env))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageNotContaining(spacedSecret);
    }

    @Test
    void rejectsSecretContainingNonAsciiInProxyModeWithoutLeakingValue() {
        String nonAsciiSecret = "test-only-proxy-secret-éàç-0123456789abcdef0123456789";
        MockEnvironment env = new MockEnvironment()
                .withProperty("MAINTENANCE_AUTH_MODE", "proxy")
                .withProperty("MAINTENANCE_PROXY_SECRET", nonAsciiSecret);

        assertThatThrownBy(() -> new MaintenanceAuthProperties(env))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageNotContaining(nonAsciiSecret);
    }

    @Test
    void rejectsSecretContainingControlCharacterInProxyMode() {
        String controlSecret = "test-only-proxy-secret-\n0123456789abcdef0123456789";
        MockEnvironment env = new MockEnvironment()
                .withProperty("MAINTENANCE_AUTH_MODE", "proxy")
                .withProperty("MAINTENANCE_PROXY_SECRET", controlSecret);

        assertThatThrownBy(() -> new MaintenanceAuthProperties(env))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageNotContaining("0123456789");
    }
}
