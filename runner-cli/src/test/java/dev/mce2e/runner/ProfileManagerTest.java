package dev.mce2e.runner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ProfileManagerTest {
    @TempDir
    Path tempDir;

    @Test
    void preparesProfileAndResetsClientDirectory() throws Exception {
        Path profileDir = tempDir.resolve("profile");
        ProfileManager.PreparedProfile prepared = ProfileManager.prepare(profileDir);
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
        ProfileManager.prepare(profileDir);
        assertFalse(Files.exists(stale));
    }
}
