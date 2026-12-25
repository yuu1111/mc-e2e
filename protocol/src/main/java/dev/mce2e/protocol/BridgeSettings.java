package dev.mce2e.protocol;

import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.Base64;

public record BridgeSettings(String side, int port, String token, Path discoveryFile) {
    private static final SecureRandom RANDOM = new SecureRandom();

    public static BridgeSettings fromEnvironment(String side, String envPrefix, Path discoveryFile) {
        String portValue = System.getenv(envPrefix + "_PORT");
        int port = 0;
        if (portValue != null && !portValue.isBlank()) {
            try {
                port = Integer.parseInt(portValue.trim());
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException(envPrefix + "_PORT must be an integer", e);
            }
            if (port < 0 || port > 65535) {
                throw new IllegalArgumentException(envPrefix + "_PORT must be between 0 and 65535");
            }
        }
        String tokenValue = System.getenv(envPrefix + "_TOKEN");
        String token = tokenValue == null || tokenValue.isBlank() ? generateToken() : tokenValue;
        return new BridgeSettings(side, port, token, discoveryFile);
    }

    public static String generateToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public boolean ephemeralPort() {
        return port == 0;
    }
}
