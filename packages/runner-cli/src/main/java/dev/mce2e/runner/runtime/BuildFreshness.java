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
            return root.resolve("build/packages/" + side.substring(0, separator) + "/direct")
                    .resolve(side.substring(separator + 1));
        }
        String module = side.equals("fabric") ? "fabric" : "agent-" + side;
        return root.resolve("build/packages/" + module + "/direct");
    }

    private static String fingerprint(Path root, String target) throws IOException {
        List<String> modules = switch (target) {
            case "client" -> List.of("protocol", "agents/agent-server", "agents/agent-client", "loaders/forge", "fixture-mod");
            case "fabric" -> List.of("protocol", "agents/agent-server", "agents/agent-client", "loaders/fabric", "fixture-mod");
            case "server" -> List.of("protocol", "agents/agent-server", "loaders/forge", "fixture-mod");
            case "runner" -> List.of("protocol", "scenario", "runner-cli");
            case "1.10.2/forge", "1.11.2/forge", "1.12.2/forge", "1.13.2/forge", "1.14.4/forge", "1.15.2/forge", "1.16.5/forge", "1.17.1/forge", "1.18.2/forge", "1.19.2/forge", "1.20.1/neoforge", "1.21.1/neoforge" ->
                    List.of("protocol", "agents/agent-client", "agents/agent-server", "loaders/forge", "fixture-mod");
            case "1.14.4/fabric", "1.15.2/fabric", "1.16.5/fabric", "1.17.1/fabric", "1.18.2/fabric", "1.19.2/fabric", "1.20.1/fabric", "1.21.1/fabric" ->
                    List.of("protocol", "agents/agent-client", "agents/agent-server", "loaders/fabric", "loaders/forge", "fixture-mod");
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
            digest.update(root.toRealPath().toString().getBytes(UTF_8));
            boolean bridge = target.contains("/");
            if (bridge) {
                include(digest, root, "src/main/access");
                if (target.endsWith("/fabric")) {
                    include(digest, root, root.relativize(direct(root, target)).resolve("launch.cfg").toString());
                } else if (target.equals("1.12.2/forge")) {
                    for (String env : List.of("client.env", "server.env")) {
                        digest.update(Files.readAllBytes(direct(root, target).resolve(env)));
                    }
                } else if (target.equals("1.20.1/neoforge")
                        || (target.endsWith("/forge") && !target.equals("1.10.2/forge") && !target.equals("1.11.2/forge"))) {
                    include(digest, root, root.relativize(direct(root, target)).resolve("mod-classes.txt").toString());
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
