package dev.mce2e.runner.runtime;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Stream;

public final class ProfileManager {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String OPTIONS_VERSION = "5141";

    private ProfileManager() {}

    public record Profile(
            int windowWidth,
            int windowHeight,
            int guiScale,
            String language,
            boolean hideSplashTexts,
            boolean fullscreen,
            boolean pauseOnLostFocus,
            String tutorialStep,
            boolean onboardAccessibility,
            double panoramaScrollSpeed,
            int renderDistance,
            int simulationDistance,
            double chunkSectionFadeInTime,
            int maxFps
    ) {}

    public record PreparedProfile(
            Path profileDir,
            Path clientGameDir,
            Path serverGameDir,
            Path profileJson,
            Path optionsFile,
            Path clientOptionsFile,
            Path clientGradleLog,
            Path serverGradleLog,
            Profile profile
    ) {}

    public static Profile defaultProfile() {
        return fromEnvironment(Map.of());
    }

    static Profile fromEnvironment(Map<String, String> environment) {
        int width = positive(environment, "MCE2E_WINDOW_WIDTH", 1280);
        int height = positive(environment, "MCE2E_WINDOW_HEIGHT", 720);
        int scale = positive(environment, "MCE2E_GUI_SCALE", 2);
        String language = environment.getOrDefault("MCE2E_LANGUAGE", "").strip();
        if (language.isEmpty()) {
            language = "en_us";
        }
        if (!language.matches("[a-z0-9_-]+")) {
            throw new IllegalArgumentException("MCE2E_LANGUAGE must be a language code such as ja_jp");
        }
        return new Profile(width, height, scale, language, true, false, false, "none", false, 0.0, 2, 5, 0.0, 30);
    }

    private static int positive(Map<String, String> environment, String name, int fallback) {
        String value = environment.get(name);
        if (value == null || value.isBlank()) {
            return fallback;
        }
        int number;
        try {
            number = Integer.parseInt(value.strip());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(name + " must be a positive integer", e);
        }
        if (number <= 0) {
            throw new IllegalArgumentException(name + " must be a positive integer");
        }
        return number;
    }

    public static PreparedProfile prepare(Path profileDir) throws IOException {
        return prepare(profileDir, fromEnvironment(System.getenv()));
    }

    public static PreparedProfile prepare(Path profileDir, Profile profile) throws IOException {
        Path normalizedProfileDir = profileDir.toAbsolutePath().normalize();
        deleteRecursively(normalizedProfileDir);
        Path clientGameDir = normalizedProfileDir.resolve("client");
        Files.createDirectories(clientGameDir);
        Path serverGameDir = normalizedProfileDir.resolve("server");
        Files.createDirectories(serverGameDir);
        Path profileJson = normalizedProfileDir.resolve("profile.json");
        Path optionsFile = normalizedProfileDir.resolve("options.txt");
        Path clientOptionsFile = clientGameDir.resolve("options.txt");
        Path clientGradleLog = normalizedProfileDir.resolve("client-gradle.log");
        Path serverGradleLog = normalizedProfileDir.resolve("server-gradle.log");
        String options = optionsText(profile);
        Files.writeString(optionsFile, options, StandardCharsets.UTF_8);
        Files.writeString(clientOptionsFile, options, StandardCharsets.UTF_8);
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("windowWidth", profile.windowWidth());
        metadata.put("windowHeight", profile.windowHeight());
        metadata.put("guiScale", profile.guiScale());
        metadata.put("language", profile.language());
        metadata.put("hideSplashTexts", profile.hideSplashTexts());
        metadata.put("fullscreen", profile.fullscreen());
        metadata.put("pauseOnLostFocus", profile.pauseOnLostFocus());
        metadata.put("tutorialStep", profile.tutorialStep());
        metadata.put("onboardAccessibility", profile.onboardAccessibility());
        metadata.put("panoramaScrollSpeed", profile.panoramaScrollSpeed());
        metadata.put("renderDistance", profile.renderDistance());
        metadata.put("simulationDistance", profile.simulationDistance());
        metadata.put("chunkSectionFadeInTime", profile.chunkSectionFadeInTime());
        metadata.put("maxFps", profile.maxFps());
        metadata.put("optionsFile", "options.txt");
        metadata.put("clientGameDir", "client");
        metadata.put("serverGameDir", "server");
        Files.writeString(profileJson, GSON.toJson(metadata) + System.lineSeparator(), StandardCharsets.UTF_8);
        return new PreparedProfile(normalizedProfileDir, clientGameDir, serverGameDir, profileJson, optionsFile, clientOptionsFile, clientGradleLog, serverGradleLog, profile);
    }

    public static String optionsText(Profile profile) {
        return String.join(System.lineSeparator(),
                "version:" + OPTIONS_VERSION,
                "graphicsPreset:\"custom\"",
                "onboardAccessibility:" + profile.onboardAccessibility(),
                "panoramaScrollSpeed:" + profile.panoramaScrollSpeed(),
                "renderDistance:" + profile.renderDistance(),
                "simulationDistance:" + profile.simulationDistance(),
                "chunkSectionFadeInTime:" + profile.chunkSectionFadeInTime(),
                "maxFps:" + profile.maxFps(),
                "tutorialStep:" + profile.tutorialStep(),
                "guiScale:" + profile.guiScale(),
                "lang:" + profile.language(),
                "fullscreen:" + profile.fullscreen(),
                "hideSplashTexts:" + profile.hideSplashTexts(),
                "pauseOnLostFocus:" + profile.pauseOnLostFocus(),
                "overrideWidth:" + profile.windowWidth(),
                "overrideHeight:" + profile.windowHeight()
        ) + System.lineSeparator();
    }

    public static void deleteRecursively(Path directory) throws IOException {
        if (!Files.exists(directory)) {
            return;
        }
        try (Stream<Path> paths = Files.walk(directory)) {
            for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(path);
            }
        }
    }
}
