package dev.mce2e.runner.runtime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ProfileManagerTest {
    @TempDir
    Path tempDir;

    @Test
    void customDisplaySettingsReachClientOptionsAndMetadata() throws Exception {
        var profile = ProfileManager.fromEnvironment(Map.of(
                "MCE2E_WINDOW_WIDTH", "1600", "MCE2E_WINDOW_HEIGHT", "900", "MCE2E_GUI_SCALE", "3",
                "MCE2E_LANGUAGE", "ja_jp"));
        var prepared = ProfileManager.prepare(tempDir.resolve("custom"), profile);
        var options = Files.readAllLines(prepared.clientOptionsFile());
        assertTrue(options.contains("overrideWidth:1600"));
        assertTrue(options.contains("overrideHeight:900"));
        assertTrue(options.contains("guiScale:3"));
        assertTrue(options.contains("lang:ja_jp"));
        var metadata = JsonParser.parseString(Files.readString(prepared.profileJson())).getAsJsonObject();
        assertEquals(1600, metadata.get("windowWidth").getAsInt());
        assertEquals(900, metadata.get("windowHeight").getAsInt());
        assertEquals(3, metadata.get("guiScale").getAsInt());
        assertEquals("ja_jp", metadata.get("language").getAsString());
    }

    @Test
    void blankLanguageUsesEnglishAndExtraOptionLinesAreRejected() {
        assertEquals("en_us", ProfileManager.fromEnvironment(Map.of("MCE2E_LANGUAGE", " ")).language());
        assertThrows(IllegalArgumentException.class,
                () -> ProfileManager.fromEnvironment(Map.of("MCE2E_LANGUAGE", "ja_jp\nfullscreen:true")));
    }

    @Test
    void displayOverridesAreIndependentAndRejectInvalidValues() {
        var profile = ProfileManager.fromEnvironment(Map.of("MCE2E_GUI_SCALE", "1", "MCE2E_WINDOW_WIDTH", " "));
        assertEquals(1280, profile.windowWidth());
        assertEquals(720, profile.windowHeight());
        assertEquals(1, profile.guiScale());
        Map.of("MCE2E_WINDOW_WIDTH", "-1", "MCE2E_WINDOW_HEIGHT", "720.5", "MCE2E_GUI_SCALE", "0")
                .forEach((key, value) -> {
                    var error = assertThrows(IllegalArgumentException.class,
                            () -> ProfileManager.fromEnvironment(Map.of(key, value)));
                    assertTrue(error.getMessage().contains(key));
                });
    }

    @Test
    void preparesProfileAndResetsClientDirectory() throws Exception {
        Path profileDir = tempDir.resolve("profile");
        ProfileManager.PreparedProfile prepared = ProfileManager.prepare(profileDir, ProfileManager.defaultProfile());
        assertTrue(Files.isRegularFile(prepared.profileJson()));
        assertTrue(Files.isRegularFile(prepared.optionsFile()));
        assertTrue(Files.isRegularFile(prepared.clientOptionsFile()));
        String options = Files.readString(prepared.clientOptionsFile());
        assertTrue(options.contains("guiScale:2"));
        assertTrue(options.contains("lang:en_us"));
        assertTrue(options.contains("hideSplashTexts:true"));
        assertTrue(options.contains("tutorialStep:none"));
        assertTrue(options.contains("onboardAccessibility:false"));
        assertTrue(options.contains("graphicsPreset:\"custom\""));
        assertTrue(options.contains("panoramaScrollSpeed:0.0"));
        assertTrue(options.contains("renderDistance:2"));
        assertTrue(options.contains("simulationDistance:5"));
        assertTrue(options.contains("chunkSectionFadeInTime:0.0"));
        assertTrue(options.contains("maxFps:30"));
        assertTrue(options.contains("overrideWidth:1280"));
        assertTrue(options.contains("overrideHeight:720"));
        JsonObject profile = JsonParser.parseString(Files.readString(prepared.profileJson())).getAsJsonObject();
        assertEquals(1280, profile.get("windowWidth").getAsInt());
        assertEquals(720, profile.get("windowHeight").getAsInt());
        assertEquals(2, profile.get("guiScale").getAsInt());
        assertEquals("en_us", profile.get("language").getAsString());
        assertTrue(profile.get("hideSplashTexts").getAsBoolean());
        assertFalse(profile.get("fullscreen").getAsBoolean());

        Path stale = prepared.clientGameDir().resolve("saves/stale.txt");
        Files.createDirectories(stale.getParent());
        Files.writeString(stale, "stale");
        for (Path game : java.util.List.of(prepared.clientGameDir(), prepared.serverGameDir())) {
            Files.writeString(Files.createDirectories(game.resolve("mods")).resolve("previous.jar"), "old");
        }
        ProfileManager.prepare(profileDir, ProfileManager.defaultProfile());
        assertFalse(Files.exists(stale));
        assertFalse(Files.exists(prepared.clientGameDir().resolve("mods/previous.jar")));
        assertFalse(Files.exists(prepared.serverGameDir().resolve("mods/previous.jar")));
    }
}
