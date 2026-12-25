package dev.mce2e.runner;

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
        return new Profile(1280, 720, 2, "en_us", true, false, false, "none", false, 0.0, 2, 5, 0.0, 30);
    }

    public static PreparedProfile prepare(Path profileDir) throws IOException {
        return prepare(profileDir, defaultProfile());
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

    static String optionsText(Profile profile) {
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

    static void deleteRecursively(Path directory) throws IOException {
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
