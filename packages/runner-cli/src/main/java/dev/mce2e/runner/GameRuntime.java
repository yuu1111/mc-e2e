package dev.mce2e.runner;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;

enum GameRuntime {
    CURRENT, MC121;

    static GameRuntime selected() {
        return fromEnvironment(System.getenv());
    }

    static GameRuntime fromEnvironment(Map<String, String> env) {
        return switch (env.getOrDefault("MCE2E_MINECRAFT", "")) {
            case "", "26.4.1" -> CURRENT;
            case "1.21.1" -> MC121;
            default -> throw new IllegalArgumentException("Expected MCE2E_MINECRAFT=26.4.1 or 1.21.1");
        };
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
        if (this == MC121) return ":packages:bridge121:" + module(loader) + ":runBridge" + side;
        String project = loader == RunnerOptions.Loader.FABRIC ? "fabric" : "agent-" + side.toLowerCase(Locale.ROOT);
        return ":packages:" + project + ":run" + side;
    }

    static Path bridgeJar(Path root, RunnerOptions.Loader loader, String version) {
        String module = module(loader);
        return root.resolve("packages/bridge121/" + module + "/build/libs/mce2e-1.21.1-" + module + "-" + version + ".jar");
    }

    static Path bridgeTestJar(Path root, RunnerOptions.Loader loader, boolean production) {
        String module = module(loader);
        String suffix = production && loader == RunnerOptions.Loader.FABRIC ? "-intermediary" : "";
        return root.resolve("packages/bridge121/" + module + "/build/libs/mce2e-test-1.21.1-" + module + suffix + ".jar");
    }

    Path javaExecutable(Map<String, String> env) throws IOException {
        String executable = ProcessLauncher.isWindows() ? "java.exe" : "java";
        if (this == CURRENT) return Path.of(System.getProperty("java.home"), "bin", executable);
        String home = env.get("JDK21");
        if (home == null || home.isBlank()) home = env.get("JAVA_HOME_21_X64");
        if (home == null || home.isBlank()) {
            throw new IOException("Minecraft 1.21.1 requires Java 21; set JDK21 or JAVA_HOME_21_X64");
        }
        Path jdk = Path.of(home).toAbsolutePath().normalize();
        Path java = jdk.resolve("bin").resolve(executable);
        Properties release = new Properties();
        if (Files.isRegularFile(jdk.resolve("release"))) {
            try (var stream = Files.newInputStream(jdk.resolve("release"))) {
                release.load(stream);
            }
        }
        String version = release.getProperty("JAVA_VERSION", "").replace("\"", "");
        if (!Files.isRegularFile(java) || !Files.isExecutable(java) || !version.matches("21([.+-].*)?")) {
            throw new IOException("Expected a Java 21 JDK at " + jdk + " (JDK21 or JAVA_HOME_21_X64)");
        }
        return java;
    }

    static Path bridgeDirect(Path root) {
        return root.resolve("packages/bridge121/build/direct");
    }

    static Path bridgeArguments(Path root, RunnerOptions.Loader loader, String side) throws IOException {
        Path args = bridgeDirect(root).resolve(loader.name().toLowerCase(Locale.ROOT)).resolve(side + ".args");
        if (!Files.isRegularFile(args) || Files.size(args) == 0) {
            throw new IOException("Missing Minecraft 1.21.1 launch arguments: " + root.relativize(args));
        }
        return args;
    }
}
