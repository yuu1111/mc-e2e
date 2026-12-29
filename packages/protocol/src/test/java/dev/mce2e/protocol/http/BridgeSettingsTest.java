package dev.mce2e.protocol.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;

class BridgeSettingsTest {
    private static final Path DISCOVERY = Path.of("mce2e-test.json");

    @Test
    void generateTokenIsUrlSafeAndUnique() {
        String first = BridgeSettings.generateToken();
        String second = BridgeSettings.generateToken();
        assertEquals(43, first.length());
        assertTrue(first.matches("[A-Za-z0-9_-]+"));
        assertFalse(first.contains("="));
        assertNotEquals(first, second);
    }

    @Test
    void fromEnvironmentUsesEphemeralPortAndGeneratedTokenWhenUnset() {
        BridgeSettings settings = BridgeSettings.fromEnvironment("client", "MCE2E_CLIENT", DISCOVERY, key -> null);
        assertEquals("client", settings.side());
        assertEquals(0, settings.port());
        assertTrue(settings.ephemeralPort());
        assertEquals(43, settings.token().length());
        assertEquals(DISCOVERY, settings.discoveryFile());
    }

    @Test
    void fromEnvironmentUsesConfiguredPortAndToken() {
        Map<String, String> env = Map.of("MCE2E_SERVER_PORT", "45678", "MCE2E_SERVER_TOKEN", "fixed-token");
        BridgeSettings settings = BridgeSettings.fromEnvironment("server", "MCE2E_SERVER", DISCOVERY, env::get);
        assertEquals(45678, settings.port());
        assertFalse(settings.ephemeralPort());
        assertEquals("fixed-token", settings.token());
    }

    @Test
    void fromEnvironmentTreatsBlankValuesAsUnset() {
        Map<String, String> env = Map.of("MCE2E_CLIENT_PORT", " ", "MCE2E_CLIENT_TOKEN", "");
        BridgeSettings settings = BridgeSettings.fromEnvironment("client", "MCE2E_CLIENT", DISCOVERY, env::get);
        assertEquals(0, settings.port());
        assertEquals(43, settings.token().length());
    }

    @Test
    void fromEnvironmentRejectsInvalidPorts() {
        for (String invalid : new String[] {"abc", "-1", "65536", "1.5"}) {
            Map<String, String> env = Map.of("MCE2E_CLIENT_PORT", invalid);
            assertThrows(IllegalArgumentException.class,
                    () -> BridgeSettings.fromEnvironment("client", "MCE2E_CLIENT", DISCOVERY, env::get),
                    invalid);
        }
    }
}
