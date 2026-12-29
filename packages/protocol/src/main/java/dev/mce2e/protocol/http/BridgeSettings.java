package dev.mce2e.protocol.http;

import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.function.Function;

public record BridgeSettings(String side, int port, String token, Path discoveryFile) {
    private static final SecureRandom RANDOM = new SecureRandom();

    public static BridgeSettings fromEnvironment(String side, String envPrefix, Path discoveryFile) {
        return fromEnvironment(side, envPrefix, discoveryFile, System::getenv);
    }

    static BridgeSettings fromEnvironment(String side, String envPrefix, Path discoveryFile, Function<String, String> env) {
        String portValue = env.apply(envPrefix + "_PORT");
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
        String tokenValue = env.apply(envPrefix + "_TOKEN");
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
