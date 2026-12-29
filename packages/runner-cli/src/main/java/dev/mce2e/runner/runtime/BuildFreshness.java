package dev.mce2e.runner.runtime;

import static java.nio.charset.StandardCharsets.UTF_8;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

final class BuildFreshness {
    private static final String REBUILD = "Run ./gradlew build :packages:runner-cli:runnerJar";

    private BuildFreshness() {}

    public static void main(String[] args) throws IOException {
        Path output = Path.of(args[2]);
        Files.createDirectories(output.getParent());
        Files.writeString(output, fingerprint(Path.of(args[0]), args[1]));
    }

    static void check(Path root, String side, PrintStream err) {
        verify(root, side, err);
        verify(root, "runner", err);
    }

    static void verify(Path root, String target, PrintStream err) {
        try (InputStream stamp = target.equals("runner")
                ? BuildFreshness.class.getResourceAsStream("/META-INF/mce2e/runner.sha256")
                : Files.newInputStream(direct(root, target).resolve("inputs.sha256"))) {
            if (stamp == null || !new String(stamp.readNBytes(65), UTF_8).equals(fingerprint(root, target))) {
                err.println("[WARN] stale " + target + " artifacts or missing build record. " + REBUILD);
            }
        } catch (IOException | UncheckedIOException | InvalidPathException | SecurityException e) {
            err.println("[WARN] possibly stale " + target + " artifacts: cannot verify build inputs. " + REBUILD);
        }
    }

    private static Path direct(Path root, String side) {
        int separator = side.indexOf('/');
        if (separator >= 0) {
            return root.resolve("packages/" + side.substring(0, separator) + "/build/direct")
                    .resolve(side.substring(separator + 1));
        }
        String module = side.equals("fabric") ? "fabric" : "agent-" + side;
        return root.resolve("packages/" + module + "/build/direct");
    }

    private static String fingerprint(Path root, String target) throws IOException {
        List<String> modules = switch (target) {
            case "client" -> List.of("protocol", "agent-server", "agent-client");
            case "fabric" -> List.of("protocol", "agent-server", "agent-client", "fabric", "test-mod");
            case "server" -> List.of("protocol", "agent-server");
            case "runner" -> List.of("protocol", "scenario", "runner-cli");
            case "bridge120/neoforge", "bridge120/fabric" -> List.of("protocol", "agent-client", "bridge120");
            case "bridge121/neoforge", "bridge121/fabric" -> List.of("protocol", "agent-client", "bridge121");
            default -> throw new IllegalArgumentException("Unknown build target");
        };
        MessageDigest digest = sha256();
        for (String file : List.of("build.gradle", "settings.gradle", "gradle.properties", "gradle.lockfile", "gradle")) {
            include(digest, root, file);
        }
        for (String module : modules) {
            String base = "packages/" + module + "/";
            for (String file : List.of("build.gradle", "gradle.properties", "gradle.lockfile", "src/main")) {
                include(digest, root, base + file);
            }
        }
        if (!target.equals("runner")) {
            include(digest, root, "src");
            digest.update(root.toRealPath().toString().getBytes(UTF_8));
            if (target.equals("fabric")) {
                include(digest, root, "packages/fabric/src/testMod");
                include(digest, root, "packages/fabric/log4j2.xml");
            }
            boolean bridge = target.startsWith("bridge");
            if (bridge) {
                String base = "packages/" + target.substring(0, target.indexOf('/')) + "/";
                String loader = target.endsWith("/fabric") ? "fabric" : "neo";
                include(digest, root, "packages/bridge121/launch.gradle");
                include(digest, root, base + "test-mod.gradle");
                include(digest, root, base + "src/testMod");
                include(digest, root, base + "src/" + (loader.equals("fabric") ? "testFabric" : "testNeo"));
                include(digest, root, base + "src/" + loader);
                include(digest, root, base + loader + "/build.gradle");
                if (target.startsWith("bridge120/")) {
                    include(digest, root, base + "src/client");
                    include(digest, root, base + "src/server");
                    include(digest, root, base + loader + "/src/main");
                }
                if (loader.equals("fabric")) {
                    include(digest, root, "packages/fabric/log4j2.xml");
                    include(digest, root, base + "build/direct/fabric/launch.cfg");
                } else if (target.equals("bridge120/neoforge")) {
                    include(digest, root, base + "build/direct/neoforge/mod-classes.txt");
                }
            }
            boolean pair = target.equals("fabric") || bridge;
            for (String file : pair ? List.of("client.args", "server.args") : List.of("launch.args")) {
                Path args = direct(root, target).resolve(file);
                digest.update(Files.readAllBytes(args));
                includeClasspath(digest, Files.readAllLines(args));
            }
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    private static void include(MessageDigest digest, Path root, String relative) throws IOException {
        Path input = root.resolve(relative);
        if (Files.notExists(input)) {
            return;
        }
        try (Stream<Path> files = Files.walk(input)) {
            for (Path path : files.filter(Files::isRegularFile).sorted().toList()) {
                digest.update(root.relativize(path).toString().replace(File.separatorChar, '/').getBytes(UTF_8));
                digest.update((byte) 0);
                digest.update(sha256().digest(Files.readAllBytes(path)));
            }
        }
    }

    private static void includeClasspath(MessageDigest digest, List<String> args) throws IOException {
        int index = args.indexOf("-classpath");
        if (index < 0 || index + 1 >= args.size()) {
            throw new IOException("Missing classpath");
        }
        String quoted = args.get(index + 1);
        if (quoted.length() < 2 || !quoted.startsWith("\"") || !quoted.endsWith("\"")) {
            throw new IOException("Unquoted classpath");
        }
        String classpath = quoted.substring(1, quoted.length() - 1).replace("\\\\", "\\");
        for (String line : args) {
            String prefix = "\"-Dfabric.addMods=";
            if (line.startsWith(prefix) && line.endsWith("\"")) {
                classpath += File.pathSeparator + line.substring(prefix.length(), line.length() - 1);
            }
        }
        for (String entry : classpath.split(Pattern.quote(File.pathSeparator))) {
            if (!entry.endsWith(".jar")) {
                continue;
            }
            BasicFileAttributes attrs = Files.readAttributes(Path.of(entry), BasicFileAttributes.class);
            digest.update((attrs.size() + ":" + attrs.lastModifiedTime() + "\n").getBytes(UTF_8));
        }
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new AssertionError(e);
        }
    }
}
