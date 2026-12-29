package dev.mce2e.runner.runtime;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;

public enum GameRuntime {
    CURRENT("26.4.1", 25, null),
    MC121("1.21.1", 21, "bridge121"),
    MC120("1.20.1", 17, "bridge120");

    private final String minecraft;
    private final int javaVersion;
    final String bridge;

    GameRuntime(String minecraft, int javaVersion, String bridge) {
        this.minecraft = minecraft;
        this.javaVersion = javaVersion;
        this.bridge = bridge;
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
        throw new IllegalArgumentException("Expected MCE2E_MINECRAFT=26.4.1, 1.21.1 or 1.20.1");
    }

    static void validateLaunch(boolean gradle, Path production, String flag) {
        if (production != null && (gradle || !Files.isRegularFile(production))) {
            throw new IllegalArgumentException(flag + " requires a Java argument file and excludes --gradle-launch");
        }
    }

    private static String module(RunnerOptions.Loader loader) {
        return loader == RunnerOptions.Loader.FABRIC ? "fabric" : "neo";
    }

    String gradleTask(RunnerOptions.Loader loader, String side) {
        if (bridge != null) {
            return ":packages:" + bridge + ":" + module(loader) + ":runBridge" + side;
        }
        String project = loader == RunnerOptions.Loader.FABRIC ? "fabric" : "agent-" + side.toLowerCase(Locale.ROOT);
        return ":packages:" + project + ":run" + side;
    }

    Path bridgeJar(Path root, RunnerOptions.Loader loader, String version) {
        String module = module(loader);
        return root.resolve("packages/" + bridge + "/" + module + "/build/libs/mce2e-" + minecraft + "-" + module + "-" + version + ".jar");
    }

    Path bridgeTestJar(Path root, RunnerOptions.Loader loader, boolean production) {
        String module = module(loader);
        String suffix = production && loader == RunnerOptions.Loader.FABRIC ? "-intermediary" : "";
        return root.resolve("packages/" + bridge + "/" + module + "/build/libs/mce2e-test-" + minecraft + "-" + module + suffix + ".jar");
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
        return root.resolve("packages/" + bridge + "/build/direct");
    }

    Path bridgeArguments(Path root, RunnerOptions.Loader loader, String side) throws IOException {
        Path args = bridgeDirect(root).resolve(loader.name().toLowerCase(Locale.ROOT)).resolve(side + ".args");
        if (!Files.isRegularFile(args) || Files.size(args) == 0) {
            throw new IOException("Missing Minecraft " + minecraft + " launch arguments: " + root.relativize(args));
        }
        return args;
    }
}
