package dev.mce2e.runner.fixture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.mce2e.runner.runtime.GameRuntime;
import dev.mce2e.runner.runtime.ProfileManager;
import dev.mce2e.runner.runtime.RunnerOptions;
import dev.mce2e.scenario.Scenario.ServerMode;
import dev.mce2e.scenario.fixture.FixtureFormatException;
import dev.mce2e.scenario.fixture.WorldFixture;
import dev.mce2e.scenario.fixture.WorldFixtureParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class FixturePacksTest {
    @TempDir
    Path repo;
    private ProfileManager.PreparedProfile profile;
    private RunnerOptions options;

    @BeforeEach
    void prepareProfile() throws IOException {
        profile = ProfileManager.prepare(repo.resolve("profile"));
        options = new RunnerOptions(repo, repo.resolve("scenario.json"), profile.profileDir(),
                repo.resolve("artifacts"), "packs", null, false, 2000);
    }

    @Test
    void stagesIntegratedPacksWithoutCreatingTheSaveAndPreservesResourceOrder() throws IOException {
        Path folder = Files.createDirectories(repo.resolve("packs/theme/assets/example"));
        Files.writeString(folder.resolve("sample.txt"), "sample");
        Files.writeString(repo.resolve("packs/theme/pack.mcmeta"), "{}");
        Path archive = zip("packs/base.zip", "pack.mcmeta");
        var fixture = fresh("""
                {"resourcePacks":["packs/theme","packs/base.zip"],"dataPacks":["packs/base.zip"]}
                """);

        var prepared = FixtureManager.prepare(fixture, options, profile, ServerMode.INTEGRATED);

        Path client = profile.clientGameDir();
        assertFalse(Files.exists(prepared.profileWorldDir()));
        assertEquals(-1L, Files.mismatch(archive, client.resolve("datapacks/base.zip")));
        assertEquals(-1L, Files.mismatch(archive, client.resolve("resourcepacks/base.zip")));
        assertEquals("sample", Files.readString(client.resolve("resourcepacks/theme/assets/example/sample.txt")));
        String selection = "resourcePacks:[\"file/theme\",\"file/base.zip\"]";
        assertTrue(Files.readAllLines(profile.clientOptionsFile()).contains(selection));
        assertTrue(Files.readAllLines(profile.optionsFile()).contains(selection));
    }

    @Test
    void installsDedicatedDataPacksInTheWorldAndEnablesThemAlongsideVanilla() throws IOException {
        Path folder = Files.createDirectories(repo.resolve("packs/rules"));
        Files.writeString(folder.resolve("pack.mcmeta"), "{}");
        zip("packs/extra.zip", "pack.mcmeta");
        var fixture = fresh("""
                {"dataPacks":["packs/rules","packs/extra.zip"]}
                """);

        FixtureManager.prepare(fixture, options, profile, ServerMode.DEDICATED);

        Path packs = profile.serverGameDir().resolve("world/datapacks");
        assertTrue(Files.isRegularFile(packs.resolve("rules/pack.mcmeta")));
        assertTrue(Files.isRegularFile(packs.resolve("extra.zip")));
        assertTrue(DedicatedServerManager.serverProperties(fixture, 25565, GameRuntime.CURRENT).lines()
                .anyMatch("initial-enabled-packs=vanilla,file/rules,file/extra.zip"::equals));
    }

    @Test
    void refusesToReplaceAPackCopiedFromTheTemplate() throws IOException {
        Path template = Files.createDirectories(repo.resolve("packages/scenario/fixtures/templates/void"));
        Files.writeString(template.resolve("level.dat"), "level");
        Files.writeString(Files.createDirectories(template.resolve("datapacks")).resolve("rules.zip"), "original");
        zip("rules.zip", "pack.mcmeta");
        var fixture = WorldFixtureParser.parse("""
                {"source":"template","worldName":"world","template":"void","runtime":{"dataPacks":["rules.zip"]}}
                """, "test");

        assertThrows(IOException.class, () -> FixtureManager.prepare(fixture, options, profile));
        assertEquals("original", Files.readString(profile.clientGameDir().resolve("saves/world/datapacks/rules.zip")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"folder", "archive.zip"})
    void requiresMetadataAtThePackRoot(String name) throws IOException {
        if (name.endsWith(".zip")) {
            zip(name, "nested/pack.mcmeta");
        } else {
            Files.writeString(Files.createDirectories(repo.resolve(name + "/nested")).resolve("pack.mcmeta"), "{}");
        }
        var fixture = fresh("{\"dataPacks\":[\"" + name + "\"]}");
        var failure = assertThrows(IOException.class, () -> FixtureManager.prepare(fixture, options, profile));
        assertTrue(failure.getMessage().contains("pack.mcmeta"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"[\"../outside\"]", "[\"packs//theme\"]", "[\"a/theme\",\"b/THEME\"]", "[1]", "null"})
    void rejectsUnsafeOrAmbiguousPathsBeforeCopying(String paths) {
        assertThrows(FixtureFormatException.class, () -> fresh("{\"resourcePacks\":" + paths + "}"));
    }

    private WorldFixture fresh(String runtime) {
        return WorldFixtureParser.parse("""
                {"source":"new","worldName":"world","generation":{"seed":1,"worldType":"flat",
                 "structures":false,"bonusChest":false,"gameMode":"creative","difficulty":"normal",
                 "allowCheats":true},"runtime":%s}
                """.formatted(runtime), "test");
    }

    private Path zip(String path, String entry) throws IOException {
        Path archive = repo.resolve(path);
        try (var zip = new ZipOutputStream(Files.newOutputStream(archive))) {
            zip.putNextEntry(new ZipEntry(entry));
            zip.write(new byte[]{'{', '}'});
        }
        return archive;
    }
}
