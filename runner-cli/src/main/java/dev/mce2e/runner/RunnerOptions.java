package dev.mce2e.runner;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public record RunnerOptions(
        Path repoRoot,
        Path scenarioPath,
        Path profileDir,
        Path artifactsDir,
        boolean updateSnapshots,
        long startupTimeoutMs
) {
    public static final long DEFAULT_STARTUP_TIMEOUT_MS = 180_000L;

    public static RunnerOptions parse(String[] rawArgs) {
        List<String> args = new ArrayList<>(Arrays.asList(rawArgs));
        if (!args.isEmpty() && args.get(0).equals("run")) {
            args.remove(0);
        }
        if (args.isEmpty()) {
            throw new IllegalArgumentException("Missing arguments; use 'run --scenario <file>'");
        }
        Path repoRoot = null;
        Path scenarioPath = null;
        Path profileDir = null;
        Path artifactsDir = null;
        boolean updateSnapshots = false;
        long startupTimeoutMs = DEFAULT_STARTUP_TIMEOUT_MS;
        for (int i = 0; i < args.size(); i++) {
            String arg = args.get(i);
            switch (arg) {
                case "--scenario" -> scenarioPath = Path.of(requireValue(args, ++i, arg));
                case "--repo-root" -> repoRoot = Path.of(requireValue(args, ++i, arg));
                case "--profile-dir" -> profileDir = Path.of(requireValue(args, ++i, arg));
                case "--artifacts-dir" -> artifactsDir = Path.of(requireValue(args, ++i, arg));
                case "--update-snapshots" -> updateSnapshots = true;
                case "--startup-timeout-ms" -> {
                    String value = requireValue(args, ++i, arg);
                    try {
                        startupTimeoutMs = Long.parseLong(value);
                    } catch (NumberFormatException e) {
                        throw new IllegalArgumentException("--startup-timeout-ms must be an integer");
                    }
                    if (startupTimeoutMs <= 0) {
                        throw new IllegalArgumentException("--startup-timeout-ms must be greater than 0");
                    }
                }
                default -> throw new IllegalArgumentException("Unknown argument: " + arg);
            }
        }
        if (scenarioPath == null) {
            throw new IllegalArgumentException("--scenario is required");
        }
        Path cwd = Path.of("").toAbsolutePath().normalize();
        repoRoot = (repoRoot == null ? cwd : repoRoot).toAbsolutePath().normalize();
        scenarioPath = scenarioPath.toAbsolutePath().normalize();
        if (!Files.isRegularFile(scenarioPath)) {
            throw new IllegalArgumentException("Scenario file not found: " + scenarioPath);
        }
        if (!Files.isRegularFile(repoRoot.resolve("settings.gradle")) || !Files.isDirectory(repoRoot.resolve("agent-client"))) {
            throw new IllegalArgumentException("--repo-root must point to the mc-e2e repository root: " + repoRoot);
        }
        if (!Files.isRegularFile(repoRoot.resolve("gradlew")) && !Files.isRegularFile(repoRoot.resolve("gradlew.bat"))) {
            throw new IllegalArgumentException("Gradle wrapper not found under repo root: " + repoRoot);
        }
        profileDir = resolveUnder(repoRoot, profileDir == null ? Path.of("profile") : profileDir);
        artifactsDir = resolveUnder(repoRoot, artifactsDir == null ? Path.of("artifacts") : artifactsDir);
        if (profileDir.equals(repoRoot) || repoRoot.startsWith(profileDir)) {
            throw new IllegalArgumentException("--profile-dir must not be the repository root or one of its ancestors");
        }
        if (artifactsDir.equals(repoRoot) || repoRoot.startsWith(artifactsDir)) {
            throw new IllegalArgumentException("--artifacts-dir must not be the repository root or one of its ancestors");
        }
        return new RunnerOptions(repoRoot, scenarioPath, profileDir, artifactsDir, updateSnapshots, startupTimeoutMs);
    }

    public static String usage() {
        return String.join(System.lineSeparator(),
                "Usage: runner-cli run --scenario <file> [options]",
                "Options:",
                "  --update-snapshots        Create or overwrite missing/mismatched snapshots",
                "  --repo-root <dir>         Repository root (default: current directory)",
                "  --profile-dir <dir>       Generated profile directory (default: <repo>/profile)",
                "  --artifacts-dir <dir>     JUnit XML and failure artifacts directory (default: <repo>/artifacts)",
                "  --startup-timeout-ms <ms> Timeout waiting for the client bridge (default: 180000)"
        );
    }

    private static Path resolveUnder(Path root, Path path) {
        Path resolved = path.isAbsolute() ? path : root.resolve(path);
        return resolved.toAbsolutePath().normalize();
    }

    private static String requireValue(List<String> args, int index, String flag) {
        if (index >= args.size()) {
            throw new IllegalArgumentException("Missing value for " + flag);
        }
        return args.get(index);
    }
}
