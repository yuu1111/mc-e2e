package dev.mce2e.runner.runtime;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.jar.JarFile;
import java.util.jar.Manifest;
import java.util.stream.Stream;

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
        GameRuntime runtime = GameRuntime.selected();
        if (!runtime.nativeQuickPlay()) {
            quickPlayWorld = null;
            quickPlayMultiplayer = null;
        }
        installMods(options, profile.clientGameDir(), ModSide.CLIENT);
        ProcessBuilder builder;
        if (options.gradleLaunch()) {
            if (runtime != GameRuntime.CURRENT) {
                configureEarlyWindow(options, profile.clientGameDir());
            }
            builder = new ProcessBuilder(clientCommand(options, profile, isWindows(), quickPlayWorld, quickPlayMultiplayer))
                    .directory(options.repoRoot().toFile());
        } else {
            builder = options.productionClient() == null
                    ? direct(options, "client", profile.clientGameDir())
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
        return ProcessDiagnostics.track(builder.start(), options, profile.profileDir(), "client");
    }

    public static Process startServer(
            RunnerOptions options,
            ProfileManager.PreparedProfile profile,
            int serverPort,
            String serverToken,
            boolean bonusChest
    ) throws IOException {
        installMods(options, profile.serverGameDir(), ModSide.SERVER);
        ProcessBuilder builder;
        if (options.gradleLaunch()) {
            builder = new ProcessBuilder(serverCommand(options, profile, isWindows(), bonusChest))
                    .directory(options.repoRoot().toFile());
        } else {
            builder = options.productionServer() == null
                    ? direct(options, "server", profile.serverGameDir())
                    : productionProcess(options.productionServer(), profile.serverGameDir());
            builder.command().add("--nogui");
            if (bonusChest) {
                builder.command().add("--bonusChest");
            }
        }
        builder.redirectErrorStream(true);
        builder.redirectOutput(profile.serverGradleLog().toFile());
        Map<String, String> environment = builder.environment();
        environment.put("MCE2E_LAUNCH_EPOCH_MS", Long.toString(System.currentTimeMillis()));
        environment.put("MCE2E_SERVER_PORT", Integer.toString(serverPort));
        environment.put("MCE2E_SERVER_TOKEN", serverToken);
        return ProcessDiagnostics.track(builder.start(), options, profile.profileDir(), "server");
    }

    enum ModSide { CLIENT, SERVER }

    private static void installMods(RunnerOptions options, Path gameDir, ModSide side) throws IOException {
        String source = System.getenv("MCE2E_MODS_DIR");
        Path external = source == null || source.isBlank() ? null : options.repoRoot().resolve(source);
        installMods(external, gameDir, side, options.testModJar(side == ModSide.CLIENT),
                options.productionMods(side == ModSide.CLIENT));
    }

    static void installMods(Path source, Path gameDir, ModSide side, Path testMod) throws IOException {
        installMods(source, gameDir, side, testMod, List.of());
    }

    private static void installMods(Path source, Path gameDir, ModSide side, Path testMod,
                                    List<Path> agents) throws IOException {
        Map<Path, Path> jars = new LinkedHashMap<>();
        if (source != null) {
            for (Path jar : jarsIn(source)) {
                addJar(jars, jar);
            }
            boolean found = !jars.isEmpty();
            for (String group : List.of("both", "client", "server")) {
                Path folder = source.resolve(group);
                if (Files.notExists(folder)) {
                    continue;
                }
                List<Path> files = jarsIn(folder);
                found |= !files.isEmpty();
                if (group.equals("both") || side.name().equalsIgnoreCase(group)) {
                    for (Path jar : files) {
                        addJar(jars, jar);
                    }
                }
            }
            if (!found) {
                throw new IOException("No mod jars in " + source);
            }
        }
        if (testMod != null) {
            addJar(jars, testMod);
        }
        for (Path jar : agents) {
            addJar(jars, jar);
        }
        Path mods = gameDir.resolve("mods");
        if (Files.exists(mods)) {
            for (Path target : jarsIn(mods)) {
                Path jar = jars.get(target.getFileName());
                if (jar == null || Files.mismatch(jar, target) != -1) {
                    throw new IOException("Unexpected or changed mod in profile: " + target + "; use a fresh profile");
                }
            }
        }
        if (jars.isEmpty()) {
            return;
        }
        Files.createDirectories(mods);
        for (Path jar : jars.values()) {
            Path target = mods.resolve(jar.getFileName());
            if (!Files.exists(target)) {
                Files.copy(jar, target);
            }
        }
    }

    private static List<Path> jarsIn(Path directory) throws IOException {
        try (Stream<Path> files = Files.list(directory)) {
            return files.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jar"))
                    .sorted().toList();
        }
    }

    private static void addJar(Map<Path, Path> jars, Path jar) throws IOException {
        Path previous = jars.putIfAbsent(jar.getFileName(), jar);
        if (previous != null && Files.mismatch(previous, jar) != -1) {
            throw new IOException("Conflicting mod jars: " + previous + " and " + jar);
        }
    }

    private static ProcessBuilder direct(RunnerOptions options, String side, Path directory) throws IOException {
        Path root = options.repoRoot();
        GameRuntime runtime = GameRuntime.selected();
        if (runtime != GameRuntime.CURRENT) {
            Path args = runtime.bridgeArguments(root, options.loader(), side);
            if (side.equals("client")) {
                configureEarlyWindow(options, directory);
            }
            BuildFreshness.check(root, runtime.minecraft + "/" + args.getParent().getFileName(), System.err);
            ProcessBuilder builder = javaProcess(args, directory);
            if (runtime == GameRuntime.MC112) {
                legacyEnvironment(builder, args.resolveSibling(side + ".env"));
            } else if (runtime.usesModClasses(options.loader())) {
                Path classes = args.resolveSibling("mod-classes.txt");
                String paths = Files.readString(classes).strip();
                if (paths.isEmpty()) {
                    throw new IOException("Empty MOD_CLASSES: " + classes);
                }
                builder.environment().put("MOD_CLASSES", paths);
            }
            return builder;
        }
        boolean fabric = options.loader() == RunnerOptions.Loader.FABRIC;
        Path args = root.resolve(fabric ? "build/packages/fabric/direct/" + side + ".args"
                : "build/packages/agent-" + side + "/direct/launch.args");
        if (!Files.isRegularFile(args) || Files.size(args) == 0) {
            if (fabric) {
                throw new IOException("Missing Fabric " + side + " launch arguments: " + root.relativize(args));
            }
            throw new IOException("Missing " + side + " launch arguments. Run ./gradlew prepareDirectLaunch or use --gradle-launch");
        }
        BuildFreshness.check(root, fabric ? "fabric" : side, System.err);
        return javaProcess(args, directory);
    }

    private static ProcessBuilder productionClient(RunnerOptions options, Path directory) throws IOException {
        configureEarlyWindow(options, directory);
        return productionProcess(options.productionClient(), directory);
    }

    private static ProcessBuilder productionProcess(Path args, Path directory) throws IOException {
        ProcessBuilder builder = javaProcess(args, directory);
        if (GameRuntime.selected() == GameRuntime.MC112) {
            legacyMixins(builder, directory.resolve("mods"));
        }
        return builder;
    }

    static void legacyEnvironment(ProcessBuilder builder, Path file) throws IOException {
        Map<String, String> vars = new LinkedHashMap<>();
        for (String line : Files.readAllLines(file)) {
            int split = line.indexOf('=');
            if (split <= 0 || vars.putIfAbsent(line.substring(0, split), line.substring(split + 1)) != null) {
                throw new IOException("Invalid LegacyDev environment: " + file);
            }
        }
        if (vars.getOrDefault("mainClass", "").isBlank()) {
            throw new IOException("Missing LegacyDev mainClass: " + file);
        }
        builder.environment().putAll(vars);
    }

    static void legacyMixins(ProcessBuilder builder, Path mods) throws IOException {
        // FML compares classpath and mods entries as File objects, without resolving ".".
        List<String> command = builder.command();
        int gameDir = command.indexOf("--gameDir");
        String root = mods.getParent().toRealPath().toString();
        if (gameDir < 0) {
            command.addAll(List.of("--gameDir", root));
        } else {
            command.set(gameDir + 1, root);
        }
        for (Path path : jarsIn(mods)) {
            try (JarFile jar = new JarFile(path.toFile())) {
                Manifest manifest = jar.getManifest();
                String configs = manifest == null ? null : manifest.getMainAttributes().getValue("MixinConfigs");
                if (configs == null) {
                    continue;
                }
                builder.environment().merge("CLASSPATH", path.toRealPath().toString(), (a, b) -> a + File.pathSeparator + b);
                for (String config : configs.split(",", -1)) {
                    String name = config.strip();
                    if (name.isEmpty() || jar.getJarEntry(name) == null) {
                        throw new IOException("Missing Mixin configuration " + name + " in " + path);
                    }
                    builder.command().addAll(List.of("--mixin", name));
                }
            }
        }
    }

    private static void configureEarlyWindow(RunnerOptions options, Path directory) throws IOException {
        if (options.headless() && options.loader() == RunnerOptions.Loader.NEOFORGE) {
            Path config = Files.createDirectories(directory.resolve("config"));
            Files.writeString(config.resolve("fml.toml"), "earlyWindowControl = false\n");
        }
    }

    private static ProcessBuilder javaProcess(Path args, Path directory) throws IOException {
        GameRuntime runtime = GameRuntime.selected();
        Path java = runtime.javaExecutable(System.getenv());
        ProcessBuilder builder = new ProcessBuilder(java.toString()).directory(directory.toFile());
        if (runtime.requiresJava8()) {
            addJava8Arguments(builder, args);
        } else {
            builder.command().add("@" + args.toAbsolutePath());
        }
        return builder;
    }

    static void addJava8Arguments(ProcessBuilder builder, Path args) throws IOException {
        boolean classpath = false;
        for (String line : Files.readAllLines(args)) {
            String value = line.startsWith("\"") ? JsonParser.parseString(line).getAsString() : line;
            if (classpath) {
                builder.environment().put("CLASSPATH", value);
                classpath = false;
            } else if (value.equals("-cp") || value.equals("-classpath")) {
                classpath = true;
            } else {
                builder.command().add(value);
            }
        }
        if (classpath) {
            throw new IOException("Missing classpath in " + args);
        }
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
        addTask(command, options, "Client");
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
        addTask(command, options, "Server");
        return command;
    }

    private static void addTask(List<String> command, RunnerOptions options, String side) {
        GameRuntime runtime = GameRuntime.selected();
        if (runtime != GameRuntime.CURRENT) {
            command.add("-Dorg.gradle.java.installations.fromEnv=" + runtime.jdkVariable()
                    + "," + runtime.javaHomeVariable() + ",JAVA_HOME");
        }
        command.add(runtime.gradleTask(options.loader(), side));
    }

    static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
    }

    public static void stopClient(BridgeClient client, Process process) {
        if (process != null && !process.isAlive()) {
            return;
        }
        boolean requested = false;
        if (client != null) {
            try {
                client.postData("/quit", new JsonObject(), 10_000L);
                requested = true;
            } catch (RuntimeException e) {
                System.err.println("Could not request client shutdown: " + e.getMessage());
            }
        }
        if (process == null) {
            return;
        }
        if (awaitExit(process, requested ? 30_000L : 5_000L)) {
            return;
        }
        terminate(process);
    }

    public static void terminate(Process process) {
        if (process == null) {
            return;
        }
        ProcessDiagnostics.terminating(process);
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
