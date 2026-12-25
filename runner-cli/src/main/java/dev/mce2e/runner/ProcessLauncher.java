package dev.mce2e.runner;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;

public final class ProcessLauncher {
    private ProcessLauncher() {}

    public static Process startClient(
            RunnerOptions options,
            ProfileManager.PreparedProfile profile,
            int clientPort,
            String clientToken,
            int serverPort,
            String serverToken,
            String quickPlayWorld
    ) throws IOException {
        boolean windows = isWindows();
        List<String> command = clientCommand(options, profile, windows, quickPlayWorld);
        ProcessBuilder builder = new ProcessBuilder(command);
        builder.directory(options.repoRoot().toFile());
        builder.redirectErrorStream(true);
        builder.redirectOutput(profile.clientGradleLog().toFile());
        Map<String, String> environment = builder.environment();
        environment.put("MCE2E_CLIENT_PORT", Integer.toString(clientPort));
        environment.put("MCE2E_CLIENT_TOKEN", clientToken);
        environment.put("MCE2E_SERVER_PORT", Integer.toString(serverPort));
        environment.put("MCE2E_SERVER_TOKEN", serverToken);
        return builder.start();
    }

    static List<String> clientCommand(RunnerOptions options, ProfileManager.PreparedProfile profile, boolean windows, String quickPlayWorld) {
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
        if (quickPlayWorld != null && !quickPlayWorld.isBlank()) {
            command.add("-Pmce2eQuickPlayWorld=" + quickPlayWorld);
        }
        command.add(":agent-client:runClient");
        return command;
    }

    static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
    }

    public static void terminate(Process process) {
        if (process == null) {
            return;
        }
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
}
