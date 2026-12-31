package dev.mce2e.runner.runtime;

import dev.mce2e.scenario.fixture.WorldFixture;
import dev.mce2e.scenario.parser.ScenarioParser;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;
import java.util.UUID;
import java.util.regex.Pattern;

public record RunnerOptions(
        Path repoRoot,
        Path scenarioPath,
        Path profileDir,
        Path artifactsDir,
        String runId,
        String templateOutput,
        boolean updateSnapshots,
        long startupTimeoutMs,
        boolean headless,
        Path suitePath,
        boolean continueOnFailure,
        boolean gradleLaunch,
        Path productionClient,
        Path productionServer,
        boolean testMod,
        Loader loader
) {
    public RunnerOptions {
        GameRuntime.validateLaunch(gradleLaunch, productionClient, "--production-client");
        GameRuntime.validateLaunch(gradleLaunch, productionServer, "--production-server");
    }

    public enum Loader {
        NEOFORGE, FORGE, FABRIC;

        public static Loader defaultLoader() {
            return GameRuntime.selected().defaultLoader();
        }

        public static Loader parse(String value) {
            return switch (value) {
                case "neoforge" -> NEOFORGE;
                case "forge" -> FORGE;
                case "fabric" -> FABRIC;
                default -> throw new IllegalArgumentException("Expected --loader neoforge, forge or fabric");
            };
        }

        public boolean isRepository(Path root) {
            GameRuntime runtime = GameRuntime.selected();
            runtime.validateLoader(this);
            if (runtime != GameRuntime.CURRENT) {
                return Files.isRegularFile(root.resolve("settings.gradle"))
                        && Files.isRegularFile(root.resolve("gradle/minecraft.gradle"));
            }
            return Files.isRegularFile(root.resolve("settings.gradle"))
                    && Files.isDirectory(root.resolve(this == FABRIC ? "packages/loaders/fabric" : "packages/agents/agent-client"));
        }
    }

    public RunnerOptions(Path repoRoot, Path scenarioPath, Path profileDir, Path artifactsDir, String runId,
                         String templateOutput, boolean updateSnapshots, long startupTimeoutMs, boolean headless,
                         Path suitePath, boolean continueOnFailure, boolean gradleLaunch, Path productionClient, boolean testMod) {
        this(repoRoot, scenarioPath, profileDir, artifactsDir, runId, templateOutput, updateSnapshots, startupTimeoutMs,
                headless, suitePath, continueOnFailure, gradleLaunch, productionClient, null, testMod, Loader.defaultLoader());
    }

    public RunnerOptions(
            Path repoRoot,
            Path scenarioPath,
            Path profileDir,
            Path artifactsDir,
            String runId,
            String templateOutput,
            boolean updateSnapshots,
            long startupTimeoutMs
    ) {
        this(repoRoot, scenarioPath, profileDir, artifactsDir, runId, templateOutput, updateSnapshots, startupTimeoutMs, false, null, false, false, null, false);
    }

    public RunnerOptions(
            Path repoRoot,
            Path scenarioPath,
            Path profileDir,
            Path artifactsDir,
            String runId,
            String templateOutput,
            boolean updateSnapshots,
            long startupTimeoutMs,
            boolean headless
    ) {
        this(repoRoot, scenarioPath, profileDir, artifactsDir, runId, templateOutput, updateSnapshots, startupTimeoutMs, headless, null, false, false, null, false);
    }

    public static final long DEFAULT_STARTUP_TIMEOUT_MS = 180_000L;
    private static final Pattern SAFE_NAME = Pattern.compile("[A-Za-z0-9._-]+");

    public static RunnerOptions parse(String[] rawArgs) {
        List<String> args = new ArrayList<>(Arrays.asList(rawArgs));
        String command = null;
        if (!args.isEmpty() && (args.get(0).equals("run") || args.get(0).equals("run-suite"))) {
            command = args.remove(0);
        }
        if (args.isEmpty()) {
            throw new IllegalArgumentException("Missing arguments; use 'run --scenario <file>' or 'run-suite --suite <file>'");
        }
        Path repoRoot = null;
        Path scenarioPath = null;
        Path suitePath = null;
        Path profileDir = null;
        Path artifactsDir = null;
        String runId = null;
        String templateOutput = null;
        boolean updateSnapshots = false;
        boolean headless = false;
        boolean continueOnFailure = false;
        boolean gradleLaunch = false;
        Loader loader = Loader.defaultLoader();
        boolean testMod = false;
        Path productionClient = null;
        Path productionServer = null;
        long startupTimeoutMs = DEFAULT_STARTUP_TIMEOUT_MS;
        for (int i = 0; i < args.size(); i++) {
            String arg = args.get(i);
            switch (arg) {
                case "--scenario" -> scenarioPath = Path.of(requireValue(args, ++i, arg));
                case "--suite" -> suitePath = Path.of(requireValue(args, ++i, arg));
                case "--continue-on-failure" -> continueOnFailure = true;
                case "--repo-root" -> repoRoot = Path.of(requireValue(args, ++i, arg));
                case "--profile-dir" -> profileDir = Path.of(requireValue(args, ++i, arg));
                case "--artifacts-dir" -> artifactsDir = Path.of(requireValue(args, ++i, arg));
                case "--run-id" -> runId = requireValue(args, ++i, arg);
                case "--template-output" -> templateOutput = requireValue(args, ++i, arg);
                case "--update-snapshots" -> updateSnapshots = true;
                case "--headless" -> headless = true;
                case "--loader" -> loader = Loader.parse(requireValue(args, ++i, arg));
                case "--gradle-launch" -> gradleLaunch = true;
                case "--test-mod" -> testMod = true;
                case "--production-client" -> productionClient = Path.of(requireValue(args, ++i, arg)).toAbsolutePath().normalize();
                case "--production-server" -> productionServer = Path.of(requireValue(args, ++i, arg)).toAbsolutePath().normalize();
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
        if ("run-suite".equals(command) && suitePath == null) {
            throw new IllegalArgumentException("--suite is required for run-suite");
        }
        if (scenarioPath == null && suitePath == null) {
            throw new IllegalArgumentException("--scenario or --suite is required");
        }
        if (scenarioPath != null && suitePath != null) {
            throw new IllegalArgumentException("Use either --scenario or --suite, not both");
        }
        if (suitePath != null && templateOutput != null) {
            throw new IllegalArgumentException("--template-output is not supported with --suite");
        }
        Path cwd = Path.of("").toAbsolutePath().normalize();
        repoRoot = (repoRoot == null ? cwd : repoRoot).toAbsolutePath().normalize();
        if (scenarioPath != null) {
            scenarioPath = scenarioPath.toAbsolutePath().normalize();
            if (!Files.isRegularFile(scenarioPath)) {
                throw new IllegalArgumentException("Scenario file not found: " + scenarioPath);
            }
        }
        if (suitePath != null) {
            suitePath = suitePath.toAbsolutePath().normalize();
            if (!Files.isRegularFile(suitePath)) {
                throw new IllegalArgumentException("Suite file not found: " + suitePath);
            }
        }
        if (!loader.isRepository(repoRoot)) {
            throw new IllegalArgumentException("--repo-root must point to the mc-e2e repository root: " + repoRoot);
        }
        if (!Files.isRegularFile(repoRoot.resolve("gradlew")) && !Files.isRegularFile(repoRoot.resolve("gradlew.bat"))) {
            throw new IllegalArgumentException("Gradle wrapper not found under repo root: " + repoRoot);
        }
        if (runId == null) {
            runId = generateRunId();
        }
        requireSafeName(runId, "--run-id");
        if (templateOutput != null) {
            requireSafeName(templateOutput, "--template-output");
        }
        profileDir = resolveUnder(repoRoot, profileDir == null ? Path.of("profile", "runs", runId) : profileDir);
        artifactsDir = resolveUnder(repoRoot, artifactsDir == null ? Path.of("artifacts", "runs", runId) : artifactsDir);
        if (profileDir.startsWith(artifactsDir) || artifactsDir.startsWith(profileDir)) {
            throw new IllegalArgumentException("--profile-dir and --artifacts-dir must not overlap");
        }
        if (profileDir.equals(repoRoot) || repoRoot.startsWith(profileDir)) {
            throw new IllegalArgumentException("--profile-dir must not be the repository root or one of its ancestors");
        }
        if (artifactsDir.equals(repoRoot) || repoRoot.startsWith(artifactsDir)) {
            throw new IllegalArgumentException("--artifacts-dir must not be the repository root or one of its ancestors");
        }
        return new RunnerOptions(repoRoot, scenarioPath, profileDir, artifactsDir, runId, templateOutput,
                updateSnapshots, startupTimeoutMs, headless, suitePath, continueOnFailure, gradleLaunch, productionClient, productionServer, testMod, loader);
    }

    String modVersion() throws IOException {
        Properties properties = new java.util.Properties();
        try (InputStream stream = Files.newInputStream(repoRoot.resolve("gradle.properties"))) {
            properties.load(stream);
        }
        String version = properties.getProperty("mod_version");
        if (version == null || version.isBlank()) {
            throw new IOException("Missing mod_version in gradle.properties");
        }
        return version;
    }

    List<Path> productionMods(boolean client) throws IOException {
        if ((client ? productionClient : productionServer) == null) {
            return List.of();
        }
        String version = modVersion();
        GameRuntime runtime = GameRuntime.selected();
        if (runtime != GameRuntime.CURRENT) {
            return List.of(runtime.bridgeJar(repoRoot, loader, version));
        }
        if (loader == Loader.FABRIC) {
            return List.of(repoRoot.resolve("build/packages/fabric/libs/mce2e-fabric-" + version + ".jar"));
        }
        return (client ? List.of("client", "server") : List.of("server")).stream().map(side -> repoRoot.resolve(
                "build/packages/agent-" + side + "/libs/mce2e-" + side + "-" + version + ".jar")).toList();
    }

    Path testModJar(boolean client) throws IOException {
        if (!testMod) {
            return null;
        }
        GameRuntime runtime = GameRuntime.selected();
        if (runtime != GameRuntime.CURRENT) {
            return runtime.bridgeTestJar(repoRoot, loader, (client ? productionClient : productionServer) != null);
        }
        return repoRoot.resolve(loader == Loader.FABRIC
                ? "build/packages/fabric/libs/mce2e-test-fabric-" + modVersion() + ".jar"
                : "build/packages/fixture-mod/libs/mce2e-test.jar");
    }

    public void requireServerMode(boolean dedicated) {
        if (!dedicated && productionServer != null) {
            throw new IllegalArgumentException("--production-server requires a dedicated server");
        }
    }

    public Path templateRoot() {
        return repoRoot.resolve("packages").resolve("scenario").resolve("worlds").resolve("templates");
    }

    public void validateOutputs() throws IOException {
        Path profile = physicalPath(profileDir);
        Path artifacts = physicalPath(artifactsDir);
        Path root = repoRoot.toRealPath();
        if (profile.startsWith(artifacts) || artifacts.startsWith(profile)
                || root.startsWith(profile) || root.startsWith(artifacts)) {
            throw new IllegalArgumentException("Overlapping output directories or repository root");
        }
        if (suitePath != null) {
            protectInput(suitePath);
        }
        if (productionClient != null) {
            protectInput(productionClient);
        }
        if (productionServer != null) {
            protectInput(productionServer);
        }
        for (Path jar : productionMods(true)) {
            protectInput(jar);
        }
        for (Path jar : productionMods(false)) {
            protectInput(jar);
        }
        if (testMod) {
            protectInput(testModJar(true));
            protectInput(testModJar(false));
        }
        GameRuntime runtime = GameRuntime.selected();
        if (runtime != GameRuntime.CURRENT) {
            protectInput(runtime.bridgeDirect(repoRoot));
        } else if (loader == Loader.FABRIC) {
            protectInput(repoRoot.resolve("build/packages/fabric/direct"));
        }
        if (templateOutput != null) {
            protectInput(templateRoot().resolve(templateOutput));
        }
        String mods = System.getenv("MCE2E_MODS_DIR");
        if (mods != null && !mods.isBlank()) {
            protectInput(repoRoot.resolve(mods));
        }
    }

    public void validateInputs(Path scenario, String fixtureFile, WorldFixture fixture) throws IOException {
        protectInput(scenario);
        protectInput(ScenarioParser.snapshotDirectory(scenario));
        if (fixtureFile != null) {
            protectInput(repoRoot.resolve(fixtureFile));
        }
        if (fixture != null) {
            validateFixtureInputs(fixture);
        }
    }

    public void validateFixtureInputs(WorldFixture fixture) throws IOException {
        if (fixture.template() != null) {
            protectInput(templateRoot().resolve(fixture.template()));
        }
        if (fixture.existingWorld() != null) {
            protectInput(repoRoot.resolve(fixture.existingWorld()));
        }
        if (fixture.runtime() != null) {
            for (String pack : fixture.runtime().dataPacks()) {
                protectInput(repoRoot.resolve(pack));
            }
            for (String pack : fixture.runtime().resourcePacks()) {
                protectInput(repoRoot.resolve(pack));
            }
        }
    }

    private void protectInput(Path input) throws IOException {
        Path path = input.toAbsolutePath().normalize();
        Path real = physicalPath(path);
        for (Path dir : List.of(profileDir, artifactsDir)) {
            Path output = dir.toAbsolutePath().normalize();
            Path target = physicalPath(output);
            if (path.startsWith(output) || output.startsWith(path) || real.startsWith(target) || target.startsWith(real)) {
                throw new IllegalArgumentException("Output directory " + dir + " overlaps input " + input);
            }
        }
    }

    private static Path physicalPath(Path path) throws IOException {
        Path absolute = path.toAbsolutePath().normalize();
        Path parent = absolute;
        while (parent.getParent() != null && Files.notExists(parent)) {
            parent = parent.getParent();
        }
        return parent.toRealPath().resolve(parent.relativize(absolute));
    }

    public String launchMode() {
        return launchMode(true);
    }

    public String launchMode(boolean dedicated) {
        if (dedicated && productionServer != null) {
            return productionClient == null ? "production-server" : "production";
        }
        if (productionClient != null) {
            return "production-client";
        }
        return gradleLaunch ? "gradle" : "direct";
    }

    public static String usage() {
        return String.join(System.lineSeparator(),
                "Usage: runner-cli run --scenario <file> [options]",
                "       runner-cli run-suite --suite <file> [options]",
                "       runner-cli drive skill | drive <verb> [options] [--json]",
                "Options:",
                "  --loader neoforge|forge|fabric  Select mod loader (default: forge only on 1.10.2/1.11.2/1.12.2/1.13.2, forge on 1.14.4/1.15.2/1.16.5/1.17.1/1.18.2/1.19.2, otherwise neoforge)",
                "  --suite <file>            Restart when the fixture or server mode changes",
                "  --production-client <file> Load agents from jars using a trusted production Java argument file",
                "  --production-server <file> Launch the dedicated server from jars using a trusted Java argument file",
                "  --gradle-launch           Use Gradle run tasks instead of direct Java launch",
                "  --continue-on-failure       Continue remaining suite scenarios after a failure",
                "  --update-snapshots        Create or overwrite missing/mismatched snapshots",
                "  --test-mod                Install the example console mod in the launch profile",
                "  --headless                Hide the client window and disable focus, mouse warp, and audio",
                "  --repo-root <dir>         Repository root (default: current directory)",
                "  --profile-dir <dir>       Generated profile directory (default: <repo>/profile/runs/<run-id>)",
                "  --artifacts-dir <dir>     JUnit XML and failure artifacts directory (default: <repo>/artifacts/runs/<run-id>)",
                "  --run-id <id>             Run identifier for default profile/artifacts directories (default: generated)",
                "  --template-output <name>  Save the newly generated world as <repo>/packages/scenario/worlds/templates/<name>",
                "  --startup-timeout-ms <ms> Timeout waiting for the client bridge (default: 180000)"
        );
    }

    public static String generateRunId() {
        String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
        String suffix = UUID.randomUUID().toString().substring(0, 6);
        return timestamp + "-" + suffix;
    }

    public static void requireSafeName(String value, String flag) {
        if (value == null || value.isBlank() || !SAFE_NAME.matcher(value).matches() || value.equals(".") || value.equals("..")) {
            throw new IllegalArgumentException(flag + " must match [A-Za-z0-9._-]+");
        }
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
