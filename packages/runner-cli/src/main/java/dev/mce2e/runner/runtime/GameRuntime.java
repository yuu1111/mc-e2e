package dev.mce2e.runner.runtime;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;

public enum GameRuntime {
    CURRENT("26.4.1", 25, RunnerOptions.Loader.NEOFORGE, true),
    MC121("1.21.1", 21, RunnerOptions.Loader.NEOFORGE, true),
    MC120("1.20.1", 17, RunnerOptions.Loader.NEOFORGE, true),
    MC119("1.19.2", 17, RunnerOptions.Loader.FORGE, false),
    MC118("1.18.2", 17, RunnerOptions.Loader.FORGE, false),
    MC117("1.17.1", 16, RunnerOptions.Loader.FORGE, false),
    MC116("1.16.5", 8, RunnerOptions.Loader.FORGE, false),
    MC115("1.15.2", 8, RunnerOptions.Loader.FORGE, false),
    MC114("1.14.4", 8, RunnerOptions.Loader.FORGE, false),
    MC113("1.13.2", 8, RunnerOptions.Loader.FORGE, false),
    MC112("1.12.2", 8, RunnerOptions.Loader.FORGE, false),
    MC111("1.11.2", 8, RunnerOptions.Loader.FORGE, false);

    final String minecraft;
    private final int javaVersion;
    private final RunnerOptions.Loader defaultLoader;
    private final boolean nativeQuickPlay;

    GameRuntime(String minecraft, int javaVersion, RunnerOptions.Loader defaultLoader, boolean nativeQuickPlay) {
        this.minecraft = minecraft;
        this.javaVersion = javaVersion;
        this.defaultLoader = defaultLoader;
        this.nativeQuickPlay = nativeQuickPlay;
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
        throw new IllegalArgumentException("Expected MCE2E_MINECRAFT=26.4.1, 1.21.1, 1.20.1, 1.19.2, 1.18.2, 1.17.1, 1.16.5, 1.15.2, 1.14.4, 1.13.2, 1.12.2 or 1.11.2");
    }

    RunnerOptions.Loader defaultLoader() {
        return defaultLoader;
    }

    public boolean nativeQuickPlay() {
        return nativeQuickPlay;
    }

    public boolean launchWrapper() {
        return this == MC111 || this == MC112;
    }

    boolean usesModClasses(RunnerOptions.Loader loader) {
        return (!launchWrapper() && loader == RunnerOptions.Loader.FORGE)
                || (this == MC120 && loader == RunnerOptions.Loader.NEOFORGE);
    }

    boolean requiresJava8() {
        return javaVersion == 8;
    }

    void validateLoader(RunnerOptions.Loader loader) {
        boolean forgeOnly = launchWrapper() || this == MC113;
        if (loader != defaultLoader() && (forgeOnly || loader != RunnerOptions.Loader.FABRIC)) {
            throw new IllegalArgumentException("Minecraft " + minecraft + " requires --loader "
                    + defaultLoader().name().toLowerCase(Locale.ROOT) + (forgeOnly ? "" : " or fabric"));
        }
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

    private Path nodeDirectory(Path root) {
        return root.resolve("build/packages").resolve(minecraft);
    }

    Path bridgeJar(Path root, RunnerOptions.Loader loader, String version) {
        String module = module(loader);
        return nodeDirectory(root).resolve(module).resolve("libs/mce2e-" + minecraft + "-" + module + "-" + version + ".jar");
    }

    Path bridgeTestJar(Path root, RunnerOptions.Loader loader, boolean production) {
        String module = module(loader);
        String suffix = production && loader == RunnerOptions.Loader.FABRIC ? "-intermediary" : "";
        if (requiresJava8()) {
            throw new IllegalArgumentException("--test-mod requires Minecraft 1.17.1 or later (GameTest): " + minecraft);
        }
        boolean namedForge = !production && usesModClasses(loader);
        return nodeDirectory(root).resolve(module).resolve(namedForge ? "devlibs" : "libs")
                .resolve("mce2e-test-" + minecraft + "-" + module + suffix + ".jar");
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
        String expected = javaVersion == 8 ? "(?:1[.])?8([._+-].*)?" : javaVersion + "([.+-].*)?";
        if (!Files.isRegularFile(java) || !Files.isExecutable(java) || !version.matches(expected)) {
            throw new IOException("Expected a Java " + javaVersion + " JDK at " + jdk
                    + " (" + jdkVariable() + " or " + javaHomeVariable() + ")");
        }
        return java;
    }

    Path bridgeDirect(Path root) {
        return nodeDirectory(root).resolve("direct");
    }

    Path bridgeArguments(Path root, RunnerOptions.Loader loader, String side) throws IOException {
        Path args = bridgeDirect(root).resolve(loader.name().toLowerCase(Locale.ROOT)).resolve(side + ".args");
        if (!Files.isRegularFile(args) || Files.size(args) == 0) {
            throw new IOException("Missing Minecraft " + minecraft + " launch arguments: " + root.relativize(args));
        }
        return args;
    }
}
