package dev.mce2e.runner.runtime;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BuildFreshnessTest {
    @TempDir
    Path root;

    @Test
    void forgeGradle22UsesOnlyArgumentFilesForDirectLaunch() throws IOException {
        for (String version : new String[] {"1.10.2", "1.11.2"}) {
            String target = version + "/forge";
            String path = "build/packages/" + version + "/direct/forge/";
            String args = "-classpath\n\"classes\"\n";
            write(path + "client.args", args);
            Path server = write(path + "server.args", args);
            BuildFreshness.main(new String[] {root.toString(), target, root.resolve(path + "inputs.sha256").toString()});
            write(path + "mod-classes.txt", "unused");
            assertEquals("", warnings(target));
            Files.writeString(server, args + "--nogui\n");
            assertStale(target);
        }
    }

    @Test
    void mc1171TracksModClassesForForgeAndLaunchConfigForFabric() throws IOException {
        for (String loader : new String[] {"forge", "fabric"}) {
            String target = "1.17.1/" + loader;
            String path = "build/packages/1.17.1/direct/" + loader + "/";
            for (String side : new String[] {"client", "server"}) {
                write(path + side + ".args", "-classpath\n\"classes\"\n");
            }
            Path config = write(path + (loader.equals("forge") ? "mod-classes.txt" : "launch.cfg"), "before");
            BuildFreshness.main(new String[] {root.toString(), target, root.resolve(path + "inputs.sha256").toString()});
            assertEquals("", warnings(target));
            Files.writeString(config, "after");
            assertStale(target);
        }
    }

    @Test
    void clientChangesLeaveServerFreshButServerChangesAffectBoth() throws IOException {
        Path client = write("packages/agents/agent-client/src/main/java/Client.java", "class A {}");
        record("client");
        record("server");
        write("packages/agents/agent-client/src/test/java/Test.java", "class Test {}");
        write("src/Old.java", "class Old {}");
        assertEquals("", warnings("client"));

        Files.writeString(client, "class B {}");
        assertStale("client");
        assertEquals("", warnings("server"));

        record("client");
        write("packages/agents/agent-server/src/main/resources/config.json", "{}");
        assertStale("client");
        assertStale("server");

        record("client");
        record("server");
        write("packages/fixture-mod/src/main/java/dev/mce2e/common/fixture/machine/MachineState.java",
                "package dev.mce2e.common.fixture.machine; class MachineState {}");
        assertStale("client");
        assertStale("server");
    }

    @Test
    void runnerTracksScenarioAndSharesProtocolWithAgents() throws IOException {
        record("client");
        String initial = runnerRecord();
        write("packages/scenario/src/main/java/Step.java", "class Step {}");
        String changed = runnerRecord();
        assertNotEquals(initial, changed);
        assertEquals("", warnings("client"));

        write("packages/protocol/src/main/java/Message.java", "class Message {}");
        assertNotEquals(changed, runnerRecord());
        assertStale("client");
    }

    @Test
    void changesToLaunchArgumentsAndClasspathJarsInvalidateTheRecord() throws IOException {
        Path args = record("server");
        assertEquals("", warnings("server"));
        Files.writeString(args, "-Xmx1g\n" + Files.readString(args));
        assertStale("server");

        record("server");
        Files.writeString(root.resolve("lib/dependency.jar"), "changed size");
        assertStale("server");
    }

    @Test
    void missingRecordAndUnreadableClasspathWarnWithoutExposingPaths() throws IOException {
        Path args = record("client");
        Files.delete(args.resolveSibling("inputs.sha256"));
        assertCannotVerify();
        record("client");
        Files.writeString(args, "-classpath\nunquoted.jar\n");
        assertCannotVerify();
        record("client");
        Files.delete(root.resolve("lib/dependency.jar"));
        assertCannotVerify();
    }

    @Test
    void fabricTracksBothLaunchFilesAndSharedSources() throws IOException {
        var path = "build/packages/fabric/direct/";
        var agent = write("lib/fabric.jar", "agent");
        String args = "\"-Dfabric.addMods=" + agent + "\"\n-classpath\n\"classes\"\n";
        write(path + "client.args", args);
        var server = write(path + "server.args", args);
        String[] record = {root.toString(), "fabric", root.resolve(path + "inputs.sha256").toString()};
        BuildFreshness.main(record);
        assertEquals("", warnings("fabric"));
        Files.writeString(server, args + "KnotServer\n");
        assertStale("fabric");
        BuildFreshness.main(record);
        Files.writeString(agent, "updated");
        assertStale("fabric");
        BuildFreshness.main(record);
        write("packages/agents/agent-client/src/main/java/Client.java", "class Client {}");
        assertStale("fabric");
    }

    @Test
    void mc1192FabricTracksLoaderSourcesConnectionSyncAndSharedForgeResources() throws IOException {
        String target = "1.19.2/fabric";
        String path = "build/packages/1.19.2/direct/fabric/";
        for (String side : new String[] {"client", "server"}) {
            write(path + side + ".args", "-classpath\n\"classes\"\n");
        }
        String[] record = {root.toString(), target, root.resolve(path + "inputs.sha256").toString()};
        BuildFreshness.main(record);
        assertEquals("", warnings(target));
        write("packages/loaders/fabric/src/main/java/dev/mce2e/v1_19_2/game/fabric/Mod.java",
                "package dev.mce2e.v1_19_2.game.fabric; class Mod {}");
        assertStale(target);
        BuildFreshness.main(record);
        write("packages/agents/agent-client/src/main/java/dev/mce2e/v1_19_2/game/window/mixin/ConnectMixinMethods.java",
                "package dev.mce2e.v1_19_2.game.window.mixin; class ConnectMixinMethods {}");
        assertStale(target);
        BuildFreshness.main(record);
        write("packages/loaders/forge/src/main/resources/v1_20_1/"
                + "data/mce2e120/structures/mce2e120.empty.nbt", "nbt");
        assertStale(target);
    }

    private void assertCannotVerify() {
        String warning = warnings("client");
        assertTrue(warning.contains("[WARN] possibly stale client"));
        assertTrue(warning.contains(":packages:runner-cli:runnerJar"));
        assertFalse(warning.contains(root.toString()));
    }

    private void assertStale(String side) {
        String warning = warnings(side);
        assertTrue(warning.contains("[WARN] stale " + side));
        assertTrue(warning.contains("./gradlew build :packages:runner-cli:runnerJar"));
    }

    private String warnings(String side) {
        var output = new ByteArrayOutputStream();
        try (var err = new PrintStream(output, true, UTF_8)) {
            BuildFreshness.verify(root, side, err);
        }
        return output.toString(UTF_8);
    }

    private Path record(String side) throws IOException {
        Path jar = root.resolve("lib/dependency.jar");
        if (Files.notExists(jar)) write("lib/dependency.jar", "jar");
        String classpath = root.resolve("classes") + File.pathSeparator + jar;
        Path args = write("build/packages/agent-" + side + "/direct/launch.args",
                "-classpath\n\"" + classpath.replace("\\", "\\\\") + "\"\nMain\n");
        BuildFreshness.main(new String[] {root.toString(), side, args.resolveSibling("inputs.sha256").toString()});
        return args;
    }

    private String runnerRecord() throws IOException {
        Path output = root.resolve("build/runner.sha256");
        BuildFreshness.main(new String[] {root.toString(), "runner", output.toString()});
        return Files.readString(output);
    }

    private Path write(String relative, String content) throws IOException {
        Path file = root.resolve(relative);
        Files.createDirectories(file.getParent());
        return Files.writeString(file, content);
    }
}
