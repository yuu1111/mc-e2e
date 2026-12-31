package dev.mce2e.runner.runtime;

import static dev.mce2e.runner.runtime.ProcessLauncher.ModSide.CLIENT;
import static dev.mce2e.runner.runtime.ProcessLauncher.ModSide.SERVER;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ProcessLauncherTest {
    @TempDir
    Path tempDir;

    @Test
    void productionRequiresAnArgumentFileAndExcludesGradleForBothVersions() throws Exception {
        Path production = Files.createFile(tempDir.resolve("production.args"));
        GameRuntime.validateLaunch(false, production, "--production-client");
        GameRuntime.validateLaunch(true, null, "--production-client");
        assertThrows(IllegalArgumentException.class, () -> GameRuntime.validateLaunch(true, production, "--production-client"));
        assertThrows(IllegalArgumentException.class, () -> GameRuntime.validateLaunch(false, tempDir, "--production-client"));
        assertThrows(IllegalArgumentException.class,
                () -> GameRuntime.fromEnvironment(Map.of("MCE2E_MINECRAFT", "1.21")));
    }

    @Test
    void versionedLaunchUsesCombinedAgentAndIntermediaryOnlyForProductionFabric() {
        checkVersionedLaunch("1.21.1", RunnerOptions.Loader.NEOFORGE, "neoforge");
        checkVersionedLaunch("1.20.1", RunnerOptions.Loader.NEOFORGE, "neoforge");
        checkVersionedLaunch("1.19.2", RunnerOptions.Loader.FORGE, "forge");
        checkVersionedLaunch("1.18.2", RunnerOptions.Loader.FORGE, "forge");
        checkVersionedLaunch("1.17.1", RunnerOptions.Loader.FORGE, "forge");
        checkVersionedLaunch("1.16.5", RunnerOptions.Loader.FORGE, "forge");
        checkVersionedLaunch("1.15.2", RunnerOptions.Loader.FORGE, "forge");
        checkVersionedLaunch("1.14.4", RunnerOptions.Loader.FORGE, "forge");
    }

    @Test
    void forgeOnlyVersionsRejectOtherLoadersAndGameTests() {
        for (String version : List.of("1.10.2", "1.11.2", "1.12.2", "1.13.2")) {
            var runtime = GameRuntime.fromEnvironment(Map.of("MCE2E_MINECRAFT", version));
            assertEquals(RunnerOptions.Loader.FORGE, runtime.defaultLoader());
            runtime.validateLoader(RunnerOptions.Loader.FORGE);
            assertThrows(IllegalArgumentException.class, () -> runtime.validateLoader(RunnerOptions.Loader.FABRIC));
            assertThrows(IllegalArgumentException.class, () -> runtime.validateLoader(RunnerOptions.Loader.NEOFORGE));
            assertFalse(runtime.nativeQuickPlay());
            assertEquals(version.equals("1.13.2"), runtime.usesModClasses(RunnerOptions.Loader.FORGE));
            assertThrows(IllegalArgumentException.class, () -> runtime.bridgeTestJar(tempDir, RunnerOptions.Loader.FORGE, false));
            assertThrows(IllegalArgumentException.class, () -> runtime.bridgeTestJar(tempDir, RunnerOptions.Loader.FORGE, true));
        }
    }

    private void checkVersionedLaunch(String minecraft, RunnerOptions.Loader primary, String primaryModule) {
        var runtime = GameRuntime.fromEnvironment(Map.of("MCE2E_MINECRAFT", minecraft));
        assertEquals(primary, runtime.defaultLoader());
        for (var loader : List.of(primary, RunnerOptions.Loader.FABRIC)) {
            runtime.validateLoader(loader);
            boolean fabric = loader == RunnerOptions.Loader.FABRIC;
            String module = fabric ? "fabric" : primaryModule;
            for (String side : List.of("Client", "Server")) {
                assertEquals(":packages:" + minecraft + ":" + module + ":runBridge" + side, runtime.gradleTask(loader, side));
            }
            Path libs = tempDir.resolve("build/packages/" + minecraft + "/" + module + "/libs");
            assertEquals(libs.resolve("mce2e-" + minecraft + "-" + module + "-4.5.6.jar"),
                    runtime.bridgeJar(tempDir, loader, "4.5.6"));
            if (List.of("1.14.4", "1.15.2", "1.16.5").contains(minecraft)) {
                assertThrows(IllegalArgumentException.class, () -> runtime.bridgeTestJar(tempDir, loader, false));
                assertThrows(IllegalArgumentException.class, () -> runtime.bridgeTestJar(tempDir, loader, true));
                continue;
            }
            Path dev = libs.resolve("mce2e-test-" + minecraft + "-" + module + ".jar");
            boolean namedForge = !fabric && !minecraft.equals("1.21.1");
            assertEquals(namedForge ? libs.resolveSibling("devlibs").resolve(dev.getFileName()) : dev,
                    runtime.bridgeTestJar(tempDir, loader, false));
            assertEquals(fabric ? libs.resolve("mce2e-test-" + minecraft + "-fabric-intermediary.jar") : dev,
                    runtime.bridgeTestJar(tempDir, loader, true));
        }
    }

    @Test
    void minecraftForgeWaitsForTitleAndUsesModClassesUnlikeFabric() {
        for (String version : List.of("1.17.1", "1.18.2", "1.19.2")) {
            var runtime = GameRuntime.fromEnvironment(Map.of("MCE2E_MINECRAFT", version));
            assertEquals(version.equals("1.17.1") ? "JDK16" : "JDK17", runtime.jdkVariable());
            assertTrue(runtime.usesModClasses(RunnerOptions.Loader.FORGE));
            assertFalse(runtime.usesModClasses(RunnerOptions.Loader.FABRIC));
            assertThrows(IllegalArgumentException.class, () -> runtime.validateLoader(RunnerOptions.Loader.NEOFORGE));
            assertFalse(runtime.nativeQuickPlay());
        }
    }

    @Test
    void gameJavaMustMatchTheSelectedReleaseForLocalAndCiLaunch() throws Exception {
        Path java = Files.createDirectories(tempDir.resolve("bin")).resolve(ProcessLauncher.isWindows() ? "java.exe" : "java");
        Files.createFile(java);
        if (!ProcessLauncher.isWindows()) assertTrue(java.toFile().setExecutable(true));
        for (var game : Map.of(GameRuntime.MC110, 8, GameRuntime.MC111, 8, GameRuntime.MC112, 8, GameRuntime.MC113, 8, GameRuntime.MC114, 8, GameRuntime.MC115, 8,
                GameRuntime.MC116, 8, GameRuntime.MC117, 16, GameRuntime.MC118, 17, GameRuntime.MC121, 21).entrySet()) {
            GameRuntime runtime = game.getKey();
            int version = game.getValue();
            assertThrows(IOException.class, () -> runtime.javaExecutable(Map.of()));
            String local = "JDK" + version;
            assertThrows(IOException.class, () -> runtime.javaExecutable(Map.of(local, System.getProperty("java.home"))));
            var ci = Map.of("JAVA_HOME_" + version + "_X64", tempDir.toString());
            Path release = tempDir.resolve("release");
            Files.writeString(release, "JAVA_VERSION=" + (version + 1));
            assertThrows(IOException.class, () -> runtime.javaExecutable(ci));
            Files.writeString(release, "JAVA_VERSION=\"" + (version == 8 ? "1.8.0_442" : version + ".0.2") + "\"");
            assertEquals(java, runtime.javaExecutable(ci));
            assertEquals(java, runtime.javaExecutable(Map.of(local, tempDir.toString())));
        }
    }

    @Test
    void java8KeepsQuotedArgumentsAndUsesTheEnvironmentForLongClasspaths() throws IOException {
        Path args = tempDir.resolve("client.args");
        Files.write(args, List.of("\"-cp\"", "\"path with spaces/lib.jar\"", "\"Main\"", "\"\"", "\"player one\""));
        ProcessBuilder builder = new ProcessBuilder("java");
        ProcessLauncher.addJava8Arguments(builder, args);
        assertEquals(List.of("java", "Main", "", "player one"), builder.command());
        assertEquals("path with spaces/lib.jar", builder.environment().get("CLASSPATH"));
    }

    @Test
    void forge1122EnvironmentPreservesMappingsAndRequiresMainClass() throws IOException {
        Path env = tempDir.resolve("server.env");
        ProcessBuilder builder = new ProcessBuilder("java");
        Files.write(env, List.of("MCP_TO_SRG=dir with =/names.srg"));
        assertThrows(IOException.class, () -> ProcessLauncher.forge1122Environment(builder, env));
        Files.write(env, List.of("mainClass=Server", "MCP_TO_SRG=dir with =/names.srg"));
        ProcessLauncher.forge1122Environment(builder, env);
        assertEquals("Server", builder.environment().get("mainClass"));
        assertEquals("dir with =/names.srg", builder.environment().get("MCP_TO_SRG"));
    }

    @Test
    void launchWrapperReceivesOnlyDeclaredMixinResourcesAndTheirJars() throws IOException {
        Path mods = Files.createDirectory(tempDir.resolve("mods"));
        Path jar = mods.resolve("agent.jar");
        var manifest = new java.util.jar.Manifest();
        manifest.getMainAttributes().putValue("Manifest-Version", "1.0");
        manifest.getMainAttributes().putValue("MixinConfigs", "common.json, client.json");
        try (var out = new java.util.jar.JarOutputStream(Files.newOutputStream(jar), manifest)) {
            out.putNextEntry(new java.util.jar.JarEntry("common.json"));
            out.putNextEntry(new java.util.jar.JarEntry("client.json"));
        }
        try (var out = new java.util.jar.JarOutputStream(Files.newOutputStream(mods.resolve("other.jar")))) {
            out.putNextEntry(new java.util.jar.JarEntry("other.json"));
        }
        ProcessBuilder builder = new ProcessBuilder("java", "Main");
        builder.environment().put("CLASSPATH", "launch.jar");
        ProcessLauncher.launchWrapperMixins(builder, mods);
        assertEquals("launch.jar" + java.io.File.pathSeparator + jar, builder.environment().get("CLASSPATH"));
        assertEquals(List.of("java", "Main", "--gameDir", tempDir.toRealPath().toString(), "--mixin", "common.json", "--mixin", "client.json"), builder.command());
        try (var out = new java.util.jar.JarOutputStream(Files.newOutputStream(jar), manifest)) {
            out.putNextEntry(new java.util.jar.JarEntry("common.json"));
        }
        assertThrows(IOException.class, () -> ProcessLauncher.launchWrapperMixins(builder, mods));
    }

    @Test
    void directArgumentsNeverFallBackToCurrentOrAnotherLoader() throws Exception {
        Path current = Files.createDirectories(tempDir.resolve("build/packages/fabric/direct"));
        for (var runtime : List.of(GameRuntime.MC121, GameRuntime.MC116, GameRuntime.MC115, GameRuntime.MC114)) {
            for (var loader : List.of(runtime.defaultLoader(), RunnerOptions.Loader.FABRIC)) {
                String folder = loader.name().toLowerCase(java.util.Locale.ROOT);
                Path dir = Files.createDirectories(tempDir.resolve("build/packages/" + runtime.minecraft + "/direct").resolve(folder));
                for (String side : List.of("client", "server")) {
                    Files.writeString(current.resolve(side + ".args"), "current");
                    Path args = Files.createFile(dir.resolve(side + ".args"));
                    assertThrows(IOException.class, () -> runtime.bridgeArguments(tempDir, loader, side));
                    Files.writeString(args, runtime.minecraft);
                    assertEquals(args, runtime.bridgeArguments(tempDir, loader, side));
                }
            }
        }
    }

    @Test
    void externalModsAreCopiedWithoutOverwritingAnotherVersion() throws Exception {
        Path source = Files.createDirectory(tempDir.resolve("external"));
        Path game = tempDir.resolve("client");
        Files.writeString(source.resolve("notes.txt"), "ignored");
        assertThrows(IOException.class,
                () -> ProcessLauncher.installMods(source, game, CLIENT, null));
        Path jar = Files.writeString(source.resolve("example.jar"), "original");
        ProcessLauncher.installMods(source, game, CLIENT, null);
        ProcessLauncher.installMods(source, game, CLIENT, null);
        Files.writeString(jar, "updated");
        assertThrows(IOException.class,
                () -> ProcessLauncher.installMods(source, game, CLIENT, null));
        assertEquals("original", Files.readString(game.resolve("mods/example.jar")));
        assertTrue(Files.notExists(game.resolve("mods/notes.txt")));
    }

    @Test
    void sideDirectoriesAugmentSharedModsWithoutLeakingAcrossPhysicalSides() throws Exception {
        Path source = Files.createDirectory(tempDir.resolve("external"));
        Path client = tempDir.resolve("client");
        Path server = tempDir.resolve("server");
        Files.writeString(Files.createDirectory(source.resolve("client")).resolve("ui.jar"), "ui");
        ProcessLauncher.installMods(source, server, SERVER, null);
        assertTrue(Files.notExists(server.resolve("mods/ui.jar")));
        Files.writeString(source.resolve("previous.jar"), "previous");
        Files.writeString(Files.createDirectory(source.resolve("both")).resolve("shared.jar"), "shared");
        Files.writeString(Files.createDirectory(source.resolve("server")).resolve("world.jar"), "world");
        ProcessLauncher.installMods(source, server, SERVER, null);
        ProcessLauncher.installMods(source, client, CLIENT, null);
        for (Path game : List.of(client, server)) {
            assertEquals("previous", Files.readString(game.resolve("mods/previous.jar")));
            assertEquals("shared", Files.readString(game.resolve("mods/shared.jar")));
        }
        assertEquals("ui", Files.readString(client.resolve("mods/ui.jar")));
        assertEquals("world", Files.readString(server.resolve("mods/world.jar")));
        assertTrue(Files.notExists(client.resolve("mods/world.jar")));
        assertTrue(Files.notExists(server.resolve("mods/ui.jar")));
    }

    @Test
    void conflictingJarsFailBeforeCopyAndUnexpectedJarsAreNeverDeleted() throws Exception {
        Path source = Files.createDirectory(tempDir.resolve("external"));
        Path client = tempDir.resolve("client");
        Files.writeString(source.resolve("example.jar"), "first");
        Files.writeString(Files.createDirectory(source.resolve("client")).resolve("example.jar"), "second");
        assertThrows(IOException.class, () -> ProcessLauncher.installMods(source, client, CLIENT, null));
        assertTrue(Files.notExists(client.resolve("mods/example.jar")));
        Path stale = Files.writeString(Files.createDirectories(client.resolve("mods")).resolve("stale.jar"), "old");
        assertThrows(IOException.class, () -> ProcessLauncher.installMods(null, client, CLIENT, null));
        assertEquals("old", Files.readString(stale));
    }

    @Test
    void fabricUsesSideSpecificJavaArgumentsAndVersionedTestMod() throws Exception {
        Path root = Files.createDirectory(tempDir.resolve("sample repo"));
        Files.createFile(root.resolve("settings.gradle"));
        Files.createFile(root.resolve("gradlew"));
        Files.writeString(root.resolve("gradle.properties"), "mod_version=7.8.9");
        Path scenario = Files.writeString(root.resolve("scenario.json"), "{}");
        Files.createDirectories(root.resolve("packages/loaders/fabric"));
        Path build = root.resolve("build/packages/fabric");
        Path direct = Files.createDirectories(build.resolve("direct"));
        Path jar = Files.createDirectories(build.resolve("libs")).resolve("mce2e-test-fabric-7.8.9.jar");
        Files.writeString(jar, "test mod");
        Path classes = Path.of(ArgumentPrinter.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        for (String side : List.of("client", "server")) {
            Files.writeString(direct.resolve(side + ".args"), "-cp \"" + classes.toString().replace('\\', '/')
                    + "\" " + ArgumentPrinter.class.getName() + " " + side);
        }
        var options = RunnerOptions.parse(new String[] {"run", "--repo-root", root.toString(),
                "--scenario", scenario.toString(), "--loader", "fabric", "--test-mod"});
        var profile = ProfileManager.prepare(options.profileDir(), ProfileManager.defaultProfile());
        var client = ProcessLauncher.startClient(options, profile, 1, "client", 2, "server", null, "localhost:1234");
        assertEquals(0, client.waitFor(), Files.readString(profile.clientGradleLog()));
        var server = ProcessLauncher.startServer(options, profile, 2, "server", true);
        assertEquals(0, server.waitFor(), Files.readString(profile.serverGradleLog()));
        assertEquals("client --width 1280 --height 720 --quickPlayMultiplayer localhost:1234",
                Files.readString(profile.clientGameDir().resolve("arguments")));
        assertEquals("server --nogui --bonusChest", Files.readString(profile.serverGameDir().resolve("arguments")));
        for (Path game : List.of(profile.clientGameDir(), profile.serverGameDir())) {
            assertEquals("test mod", Files.readString(game.resolve("mods").resolve(jar.getFileName())));
        }
    }

    @Test
    void fabricLaunchModesUseTheSelectedLoaderInBothProcesses() throws Exception {
        Files.createFile(tempDir.resolve("settings.gradle"));
        Files.createFile(tempDir.resolve("gradlew"));
        Files.writeString(tempDir.resolve("gradle.properties"), "mod_version=4.5.6");
        Files.createDirectories(tempDir.resolve("packages/loaders/fabric"));
        Path libs = Files.createDirectories(tempDir.resolve("build/packages/fabric/libs"));
        Path file = Files.writeString(tempDir.resolve("scenario.json"), "{}");
        var profile = ProfileManager.prepare(tempDir.resolve("game"), ProfileManager.defaultProfile());
        var gradle = RunnerOptions.parse(new String[]{"run", "--loader", "fabric", "--gradle-launch",
                "--repo-root", tempDir.toString(), "--scenario", file.toString()});
        assertEquals(":packages:fabric:runClient", ProcessLauncher.clientCommand(gradle, profile, false, null, null).getLast());
        assertEquals(":packages:fabric:runServer", ProcessLauncher.serverCommand(gradle, profile, false, false).getLast());
        var production = RunnerOptions.parse(new String[]{"run", "--loader", "fabric", "--production-client",
                file.toString(), "--repo-root", tempDir.toString(), "--scenario", file.toString()});
        assertEquals(List.of(libs.resolve("mce2e-fabric-4.5.6.jar")), production.productionMods(true));
        assertEquals(List.of(), production.productionMods(false));
    }

    @Test
    void productionServerUsesItsOwnArgumentFileAndOnlyServerJars() throws Exception {
        Files.createFile(tempDir.resolve("settings.gradle"));
        Files.createFile(tempDir.resolve("gradlew"));
        Files.createDirectories(tempDir.resolve("packages/agents/agent-client"));
        Files.writeString(tempDir.resolve("gradle.properties"), "mod_version=1.2.3");
        Path suite = Files.writeString(tempDir.resolve("suite.json"), "{}");
        Path classes = Path.of(ArgumentPrinter.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        Path args = Files.writeString(tempDir.resolve("server args.txt"), "-cp \"" + classes.toString().replace('\\', '/')
                    + "\" " + ArgumentPrinter.class.getName() + " distribution");
        Path jar = Files.createDirectories(tempDir.resolve("build/packages/agent-server/libs")).resolve("mce2e-server-1.2.3.jar");
        Files.writeString(jar, "server");
        Files.writeString(Files.createDirectories(tempDir.resolve("build/packages/fixture-mod/libs")).resolve("mce2e-test.jar"), "fixture");
        var options = RunnerOptions.parse(new String[]{"run-suite", "--suite", suite.toString(), "--repo-root", tempDir.toString(),
                "--production-server", args.toString(), "--test-mod"});
        assertEquals("direct", options.launchMode(false));
        assertEquals("production-server", options.launchMode(true));
        assertEquals(List.of(), options.productionMods(true));
        var profile = ProfileManager.prepare(options.profileDir(), ProfileManager.defaultProfile());
        var server = ProcessLauncher.startServer(options, profile, 2, "server", true);
        assertEquals(0, server.waitFor(), Files.readString(profile.serverGradleLog()));
        Path game = profile.serverGameDir();
        assertEquals("distribution --nogui --bonusChest", Files.readString(game.resolve("arguments")));
        assertEquals("server", Files.readString(game.resolve("mods").resolve(jar.getFileName())));
        assertEquals("fixture", Files.readString(game.resolve("mods/mce2e-test.jar")));
    }

    public static class ArgumentPrinter {
        public static void main(String[] args) throws IOException {
            Files.writeString(Path.of("arguments"), String.join(" ", args));
        }
    }

    @Test
    void buildsClientCommandWithProfileProperties() throws Exception {
        Files.writeString(tempDir.resolve("settings.gradle"), "rootProject.name = 'test'\n");
        Files.createDirectories(tempDir.resolve("packages/agents/agent-client"));
        Files.writeString(tempDir.resolve("gradlew"), "#!/bin/sh\n");
        Path scenario = tempDir.resolve("scenario.json");
        Files.writeString(scenario, "{}");
        RunnerOptions options = RunnerOptions.parse(new String[] {
                "run", "--scenario", scenario.toString(), "--repo-root", tempDir.toString()
        });
        var display = ProfileManager.fromEnvironment(java.util.Map.of(
                "MCE2E_WINDOW_WIDTH", "1600", "MCE2E_WINDOW_HEIGHT", "900"));
        ProfileManager.PreparedProfile profile = ProfileManager.prepare(tempDir.resolve("profile"), display);
        List<String> unix = ProcessLauncher.clientCommand(options, profile, false, null, null);
        assertTrue(unix.get(0).endsWith("gradlew"));
        assertTrue(unix.contains("--no-daemon"));
        assertTrue(unix.contains("--no-configuration-cache"));
        assertTrue(unix.contains("-Pmce2eClientGameDir=" + profile.clientGameDir().toAbsolutePath()));
        assertTrue(unix.contains("-Pmce2eWindowWidth=1600"));
        assertTrue(unix.contains("-Pmce2eWindowHeight=900"));
        assertEquals(":packages:agent-client:runClient", unix.get(unix.size() - 1));

        List<String> windows = ProcessLauncher.clientCommand(options, profile, true, null, null);
        assertEquals("cmd.exe", windows.get(0));
        assertEquals("/c", windows.get(1));
        assertTrue(windows.get(2).endsWith("gradlew.bat"));

        List<String> quickPlay = ProcessLauncher.clientCommand(options, profile, false, "mce2e-world", null);
        assertTrue(quickPlay.contains("-Pmce2eQuickPlayWorld=mce2e-world"));

        List<String> multiplayer = ProcessLauncher.clientCommand(options, profile, false, null, "127.0.0.1:25565");
        assertTrue(multiplayer.contains("-Pmce2eQuickPlayMultiplayer=127.0.0.1:25565"));

        List<String> server = ProcessLauncher.serverCommand(options, profile, false, true);
        assertTrue(server.contains("-Pmce2eServerGameDir=" + profile.serverGameDir().toAbsolutePath()));
        assertTrue(server.contains("-Pmce2eBonusChest=true"));
        assertEquals(":packages:agent-server:runServer", server.get(server.size() - 1));
    }
}
