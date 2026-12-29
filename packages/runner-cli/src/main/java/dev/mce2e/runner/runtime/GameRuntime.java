package dev.mce2e.runner.runtime;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;

public enum GameRuntime {
    CURRENT("26.4.1", 25),
    MC121("1.21.1", 21),
    MC120("1.20.1", 17),
    MC119("1.19.2", 17),
    MC118("1.18.2", 17);

    final String minecraft;
    private final int javaVersion;

    GameRuntime(String minecraft, int javaVersion) {
        this.minecraft = minecraft;
        this.javaVersion = javaVersion;
    }

    String jdkVariable() {
        return "JDK" + javaVersion;
    }

    String javaHomeVariable() {
        return "JAVA_HOME_" + javaVersion + "_X64";
    }

    public static GameRuntime selected() {
        return fromEnvironment(System.getenv());
    }

    static GameRuntime fromEnvironment(Map<String, String> env) {
        String version = env.getOrDefault("MCE2E_MINECRAFT", "");
        if (version.isEmpty()) {
            return CURRENT;
        }
        for (GameRuntime runtime : values()) {
            if (runtime.minecraft.equals(version)) {
                return runtime;
            }
        }
        throw new IllegalArgumentException("Expected MCE2E_MINECRAFT=26.4.1, 1.21.1, 1.20.1, 1.19.2 or 1.18.2");
    }

    RunnerOptions.Loader defaultLoader() {
        return this == MC119 || this == MC118 ? RunnerOptions.Loader.FORGE : RunnerOptions.Loader.NEOFORGE;
    }

    public boolean nativeQuickPlay() {
        return this != MC119 && this != MC118;
    }

    boolean usesModClasses(RunnerOptions.Loader loader) {
        return javaVersion == 17 && loader != RunnerOptions.Loader.FABRIC;
    }

    void validateLoader(RunnerOptions.Loader loader) {
        if (loader != defaultLoader() && loader != RunnerOptions.Loader.FABRIC) {
            throw new IllegalArgumentException("Minecraft " + minecraft + " requires --loader "
                    + defaultLoader().name().toLowerCase(Locale.ROOT) + " or fabric");
        }
    }

    List<String> joinArguments(String address) {
        if (nativeQuickPlay()) {
            return List.of("--quickPlayMultiplayer", address);
        }
        int separator = address.lastIndexOf(':');
        return List.of("--server", address.substring(0, separator), "--port", address.substring(separator + 1));
    }

    static void validateLaunch(boolean gradle, Path production, String flag) {
        if (production != null && (gradle || !Files.isRegularFile(production))) {
            throw new IllegalArgumentException(flag + " requires a Java argument file and excludes --gradle-launch");
        }
    }

    private static String module(RunnerOptions.Loader loader) {
        return switch (loader) {
            case FORGE -> "forge";
            case FABRIC -> "fabric";
            case NEOFORGE -> "neo";
        };
    }

    String gradleTask(RunnerOptions.Loader loader, String side) {
        if (this != CURRENT) {
            return ":packages:" + minecraft + ":" + module(loader) + ":runBridge" + side;
        }
        String project = loader == RunnerOptions.Loader.FABRIC ? "fabric" : "agent-" + side.toLowerCase(Locale.ROOT);
        return ":packages:" + project + ":run" + side;
    }

    Path bridgeJar(Path root, RunnerOptions.Loader loader, String version) {
        String module = module(loader);
        return root.resolve(".multiver/legacy/" + minecraft + "/" + module + "/build/libs/mce2e-" + minecraft + "-" + module + "-" + version + ".jar");
    }

    Path bridgeTestJar(Path root, RunnerOptions.Loader loader, boolean production) {
        String module = module(loader);
        String suffix = production && loader == RunnerOptions.Loader.FABRIC ? "-intermediary" : "";
        return root.resolve(".multiver/legacy/" + minecraft + "/" + module + "/build/libs/mce2e-test-" + minecraft + "-" + module + suffix + ".jar");
    }

    public Path javaExecutable(Map<String, String> env) throws IOException {
        String executable = ProcessLauncher.isWindows() ? "java.exe" : "java";
        if (this == CURRENT) {
            return Path.of(System.getProperty("java.home"), "bin", executable);
        }
        String home = env.get(jdkVariable());
        if (home == null || home.isBlank()) {
            home = env.get(javaHomeVariable());
        }
        if (home == null || home.isBlank()) {
            throw new IOException("Minecraft " + minecraft + " requires Java " + javaVersion
                    + "; set " + jdkVariable() + " or " + javaHomeVariable());
        }
        Path jdk = Path.of(home).toAbsolutePath().normalize();
        Path java = jdk.resolve("bin").resolve(executable);
        Properties release = new Properties();
        if (Files.isRegularFile(jdk.resolve("release"))) {
            try (InputStream stream = Files.newInputStream(jdk.resolve("release"))) {
                release.load(stream);
            }
        }
        String version = release.getProperty("JAVA_VERSION", "").replace("\"", "");
        if (!Files.isRegularFile(java) || !Files.isExecutable(java) || !version.matches(javaVersion + "([.+-].*)?")) {
            throw new IOException("Expected a Java " + javaVersion + " JDK at " + jdk
                    + " (" + jdkVariable() + " or " + javaHomeVariable() + ")");
        }
        return java;
    }

    Path bridgeDirect(Path root) {
        return root.resolve(".multiver/legacy/" + minecraft + "/build/direct");
    }

    Path bridgeArguments(Path root, RunnerOptions.Loader loader, String side) throws IOException {
        Path args = bridgeDirect(root).resolve(loader.name().toLowerCase(Locale.ROOT)).resolve(side + ".args");
        if (!Files.isRegularFile(args) || Files.size(args) == 0) {
            throw new IOException("Missing Minecraft " + minecraft + " launch arguments: " + root.relativize(args));
        }
        return args;
    }
}
