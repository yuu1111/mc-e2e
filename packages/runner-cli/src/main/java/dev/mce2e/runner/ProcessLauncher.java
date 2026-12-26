package dev.mce2e.runner;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;

public final class ProcessLauncher {
    private ProcessLauncher() {}

    public static Process startClient(
            RunnerOptions options,
            ProfileManager.PreparedProfile profile,
            int clientPort,
            String clientToken,
            int serverPort,
            String serverToken,
            String quickPlayWorld,
            String quickPlayMultiplayer
    ) throws IOException {
        ProcessBuilder builder;
        if (options.gradleLaunch()) {
            builder = new ProcessBuilder(clientCommand(options, profile, isWindows(), quickPlayWorld, quickPlayMultiplayer))
                    .directory(options.repoRoot().toFile());
        } else {
            builder = options.productionClient() == null
                    ? direct(options.repoRoot(), "client", profile.clientGameDir())
                    : productionClient(options, profile.clientGameDir());
            builder.command().addAll(List.of("--width", Integer.toString(profile.profile().windowWidth()),
                    "--height", Integer.toString(profile.profile().windowHeight())));
            if (quickPlayWorld != null && !quickPlayWorld.isBlank()) {
                builder.command().addAll(List.of("--quickPlaySingleplayer", quickPlayWorld));
            }
            if (quickPlayMultiplayer != null && !quickPlayMultiplayer.isBlank()) {
                builder.command().addAll(List.of("--quickPlayMultiplayer", quickPlayMultiplayer));
            }
        }
        builder.redirectErrorStream(true);
        builder.redirectOutput(profile.clientGradleLog().toFile());
        Map<String, String> environment = builder.environment();
        environment.put("MCE2E_LAUNCH_EPOCH_MS", Long.toString(System.currentTimeMillis()));
        environment.put("MCE2E_CLIENT_PORT", Integer.toString(clientPort));
        Path artifacts = options.repoRoot().resolve("artifacts");
        Path output = options.artifactsDir().startsWith(artifacts) ? options.artifactsDir()
                : artifacts.resolve("recordings").resolve(options.runId());
        environment.put("MCE2E_VIDEO_DIR", output.resolve("video").toAbsolutePath().normalize().toString());
        installMods(options, profile.clientGameDir());
        environment.put("MCE2E_CLIENT_TOKEN", clientToken);
        environment.put("MCE2E_SERVER_PORT", Integer.toString(serverPort));
        environment.put("MCE2E_SERVER_TOKEN", serverToken);
        if (options.headless()) {
            environment.put("MCE2E_HEADLESS", "true");
            environment.put("ALSOFT_DRIVERS", "null");
            environment.put("SDL_AUDIODRIVER", "dummy");
        } else {
            environment.remove("MCE2E_HEADLESS");
        }
        return builder.start();
    }

    public static Process startServer(
            RunnerOptions options,
            ProfileManager.PreparedProfile profile,
            int serverPort,
            String serverToken,
            boolean bonusChest
    ) throws IOException {
        ProcessBuilder builder;
        if (options.gradleLaunch()) {
            builder = new ProcessBuilder(serverCommand(options, profile, isWindows(), bonusChest))
                    .directory(options.repoRoot().toFile());
        } else {
            builder = direct(options.repoRoot(), "server", profile.serverGameDir());
            builder.command().add("--nogui");
            if (bonusChest) builder.command().add("--bonusChest");
        }
        builder.redirectErrorStream(true);
        builder.redirectOutput(profile.serverGradleLog().toFile());
        Map<String, String> environment = builder.environment();
        environment.put("MCE2E_LAUNCH_EPOCH_MS", Long.toString(System.currentTimeMillis()));
        environment.put("MCE2E_SERVER_PORT", Integer.toString(serverPort));
        environment.put("MCE2E_SERVER_TOKEN", serverToken);
        installMods(options, profile.serverGameDir());
        return builder.start();
    }

    private static void installMods(RunnerOptions options, Path gameDir) throws IOException {
        String source = System.getenv("MCE2E_MODS_DIR");
        if (source != null && !source.isBlank()) {
            installExternalMods(options.repoRoot().resolve(source), gameDir);
        }
        if (!options.testMod()) {
            if (Files.exists(gameDir.resolve("mods/mce2e-test.jar"))) {
                throw new IOException("Profile contains test mod; select --test-mod or use a fresh profile");
            }
            return;
        }
        Path jar = options.repoRoot().resolve("packages/test-mod/build/libs/mce2e-test.jar");
        Path target = Files.createDirectories(gameDir.resolve("mods")).resolve(jar.getFileName());
        if (!Files.exists(target)) Files.copy(jar, target);
        else if (Files.mismatch(jar, target) != -1) throw new IOException("Test mod differs; use a fresh profile");
    }

    static void installExternalMods(Path source, Path gameDir) throws IOException {
        try (var files = Files.list(source)) {
            var jars = files.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().endsWith(".jar")).sorted().toList();
            if (jars.isEmpty()) throw new IOException("No mod jars in " + source);
            Path mods = Files.createDirectories(gameDir.resolve("mods"));
            for (Path jar : jars) {
                Path target = mods.resolve(jar.getFileName());
                if (!Files.exists(target)) Files.copy(jar, target);
                else if (Files.mismatch(jar, target) != -1) {
                    throw new IOException("Mod differs: " + target + "; use a fresh profile");
                }
            }
        }
    }

    private static ProcessBuilder direct(Path root, String side, Path directory) throws IOException {
        Path args = root.resolve("packages/agent-" + side + "/build/direct/launch.args");
        if (!Files.isRegularFile(args) || Files.size(args) == 0) {
            throw new IOException("Missing " + side + " launch arguments. Run ./gradlew prepareDirectLaunch or use --gradle-launch");
        }
        BuildFreshness.check(root, side, System.err);
        return javaProcess(args, directory);
    }

    private static ProcessBuilder productionClient(RunnerOptions options, Path directory) throws IOException {
        Path mods = Files.createDirectories(directory.resolve("mods"));
        if (options.headless()) {
            Path config = Files.createDirectories(directory.resolve("config"));
            Files.writeString(config.resolve("fml.toml"), "earlyWindowControl = false\n");
        }
        java.util.Properties properties = new java.util.Properties();
        try (var stream = Files.newInputStream(options.repoRoot().resolve("gradle.properties"))) {
            properties.load(stream);
        }
        for (String side : List.of("client", "server")) {
            String file = "mce2e-" + side + "-" + properties.getProperty("mod_version") + ".jar";
            Path jar = options.repoRoot().resolve("packages/agent-" + side + "/build/libs").resolve(file);
            Files.copy(jar, mods.resolve(file));
        }
        return javaProcess(options.productionClient(), directory);
    }

    private static ProcessBuilder javaProcess(Path args, Path directory) {
        Path java = Path.of(System.getProperty("java.home"), "bin", isWindows() ? "java.exe" : "java");
        return new ProcessBuilder(java.toString(), "@" + args.toAbsolutePath()).directory(directory.toFile());
    }

    static List<String> clientCommand(
            RunnerOptions options,
            ProfileManager.PreparedProfile profile,
            boolean windows,
            String quickPlayWorld,
            String quickPlayMultiplayer
    ) {
        List<String> command = new ArrayList<>();
        if (windows) {
            command.add("cmd.exe");
            command.add("/c");
        }
        command.add(options.repoRoot().resolve(windows ? "gradlew.bat" : "gradlew").toString());
        command.add("--no-daemon");
        command.add("--no-configuration-cache");
        command.add("--console=plain");
        command.add("-Pmce2eClientGameDir=" + profile.clientGameDir().toAbsolutePath());
        command.add("-Pmce2eWindowWidth=" + profile.profile().windowWidth());
        command.add("-Pmce2eWindowHeight=" + profile.profile().windowHeight());
        if (options.headless()) {
            command.add("-Pmce2eHeadless=true");
        }
        if (quickPlayWorld != null && !quickPlayWorld.isBlank()) {
            command.add("-Pmce2eQuickPlayWorld=" + quickPlayWorld);
        }
        if (quickPlayMultiplayer != null && !quickPlayMultiplayer.isBlank()) {
            command.add("-Pmce2eQuickPlayMultiplayer=" + quickPlayMultiplayer);
        }
        command.add(":packages:agent-client:runClient");
        return command;
    }

    static List<String> serverCommand(
            RunnerOptions options,
            ProfileManager.PreparedProfile profile,
            boolean windows,
            boolean bonusChest
    ) {
        List<String> command = new ArrayList<>();
        if (windows) {
            command.add("cmd.exe");
            command.add("/c");
        }
        command.add(options.repoRoot().resolve(windows ? "gradlew.bat" : "gradlew").toString());
        command.add("--no-daemon");
        command.add("--no-configuration-cache");
        command.add("--console=plain");
        command.add("-Pmce2eServerGameDir=" + profile.serverGameDir().toAbsolutePath());
        if (bonusChest) {
            command.add("-Pmce2eBonusChest=true");
        }
        command.add(":packages:agent-server:runServer");
        return command;
    }

    static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
    }

    public static void terminate(Process process) {
        if (process == null) {
            return;
        }
        List<ProcessHandle> descendants = process.descendants().toList();
        for (ProcessHandle descendant : descendants) {
            descendant.destroy();
        }
        try {
            if (process.waitFor(5, TimeUnit.SECONDS)) {
                for (ProcessHandle descendant : descendants) {
                    if (descendant.isAlive()) {
                        descendant.destroyForcibly();
                    }
                }
                return;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        for (ProcessHandle descendant : descendants) {
            if (descendant.isAlive()) {
                descendant.destroyForcibly();
            }
        }
        process.destroyForcibly();
        try {
            process.waitFor(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    public static boolean awaitExit(Process process, long timeoutMs) {
        if (process == null) {
            return true;
        }
        try {
            return process.waitFor(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }
}
