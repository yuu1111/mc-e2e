package dev.mce2e.runner;

import com.google.gson.Gson;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.lang.management.OperatingSystemMXBean;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class ProcessDiagnostics {
    private static final ScopedValue<List<ProcessDiagnostics>> ACTIVE = ScopedValue.newInstance();
    private static final Pattern EVENT = Pattern.compile("OutOfMemoryError|BindException|AccessViolation|EXCEPTION_ACCESS_VIOLATION|"
            + "SIGSEGV|SIGABRT|Vulkan|SDL|OpenAL|TextureAtlas|Created window|graphics device|mc-e2e (?:client|server) bridge listening",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern DRIVER = Pattern.compile("Using graphics backend Vulkan, using drivers: "
            + "([0-9.]{1,20}) (NVIDIA|AMD|Intel|Mesa) ([0-9.]{1,24})$");
    private static final Pattern SDL = Pattern.compile("SDL revision: SDL-([0-9.]{1,20})(?:-[0-9a-f]+)?$");
    private static final Pattern LEVEL = Pattern.compile("FATAL|ERROR|WARN|INFO");

    private final Process process;
    private final RunnerOptions options;
    private final Path profile;
    private final String side;
    private final Instant startedAt;
    private String phase;
    private String failure;
    private boolean detached;

    private ProcessDiagnostics(Process process, RunnerOptions options, Path profile, String side) {
        this.process = process;
        this.options = options;
        this.profile = profile;
        this.side = side;
        this.startedAt = process.info().startInstant().orElse(null);
        this.phase = side + "-start";
    }

    static <T, E extends Throwable> T monitor(ScopedValue.CallableOp<T, E> run) throws E {
        ArrayList<ProcessDiagnostics> children = new ArrayList<ProcessDiagnostics>(2);
        try {
            return ScopedValue.where(ACTIVE, children).call(run);
        } finally {
            // Process.onExit can overflow the Windows JVM reaper stack with StackShadowPages=32.
            for (ProcessDiagnostics child : children) {
                child.detach();
            }
        }
    }

    static Process track(Process process, RunnerOptions options, Path profile, String side) {
        if (ACTIVE.isBound()) {
            ProcessDiagnostics child = new ProcessDiagnostics(process, options, profile, side);
            ACTIVE.get().add(child);
        }
        return process;
    }

    static void check() {
        if (!ACTIVE.isBound()) {
            return;
        }
        for (ProcessDiagnostics child : ACTIVE.get()) {
            String message = child.record();
            if (message != null) {
                throw new BridgeClient.BridgeStartupException(message);
            }
        }
    }

    static void phase(String phase) {
        if (!ACTIVE.isBound()) {
            return;
        }
        for (ProcessDiagnostics child : ACTIVE.get()) {
            child.transition(phase);
        }
    }

    static void terminating(Process process) {
        if (!ACTIVE.isBound()) {
            return;
        }
        for (ProcessDiagnostics child : ACTIVE.get()) {
            if (child.process == process) {
                child.detach();
            }
        }
    }

    private void transition(String next) {
        record();
        phase = next;
    }

    private void detach() {
        record();
        detached = true;
    }

    private String record() {
        if (detached || failure != null || process.isAlive()) {
            return failure;
        }
        int code = process.exitValue();
        if (code == 0 && phase.equals("shutdown")) {
            return null;
        }
        Instant detected = Instant.now();
        String hex = "0x%08X".formatted(code);
        failure = side + " process " + process.pid() + " exited with code " + code + " (" + hex + ") at " + detected + " during " + phase;
        try {
            LinkedHashMap<String, Object> report = new LinkedHashMap<String, Object>();
            report.put("side", side);
            report.put("pid", process.pid());
            report.put("pidKind", options.gradleLaunch() ? "gradle-launcher" : "game");
            report.put("startedAt", startedAt == null ? null : startedAt.toString());
            report.put("detectedAt", detected.toString());
            report.put("exitCode", code);
            report.put("exitHex", hex);
            report.put("phase", phase);
            report.put("loader", options.loader().name().toLowerCase(Locale.ROOT));
            boolean client = side.equals("client");
            boolean production = (client ? options.productionClient() : options.productionServer()) != null;
            report.put("launchMode", production ? "production-" + side : options.gradleLaunch() ? "gradle" : "direct");
            report.put("headless", options.headless());
            OperatingSystemMXBean os = ManagementFactory.getOperatingSystemMXBean();
            report.put("os", os.getName());
            report.put("osVersion", os.getVersion());
            report.put("testMod", options.testMod());
            report.put("externalModsConfigured", !System.getenv().getOrDefault("MCE2E_MODS_DIR", "").isBlank());
            report.put("arch", os.getArch());
            report.put("runnerJava", Runtime.version().toString());
            report.put("processors", os.getAvailableProcessors());
            if (os instanceof com.sun.management.OperatingSystemMXBean memory) {
                report.put("totalMemoryBytes", memory.getTotalMemorySize());
                report.put("freeMemoryBytes", memory.getFreeMemorySize());
            }
            Path game = profile.resolve(side);
            report.put("jvmCrashFile", crashFile(game));
            LinkedHashMap<String, Long> markers = new LinkedHashMap<String, Long>();
            report.put("launcherTail", tail(profile.resolve(side + "-gradle.log"), markers, report));
            report.put("latestTail", tail(game.resolve("logs/latest.log"), markers, report));
            report.put("startupMarkers", markers);
            Files.writeString(profile.resolve(side + "-exit.json"), new Gson().toJson(report), StandardOpenOption.CREATE_NEW);
        } catch (IOException | RuntimeException e) {
            System.err.println("Could not save " + side + " exit diagnostics: " + e.getClass().getSimpleName());
        }
        return failure;
    }

    private static boolean crashFile(Path game) {
        try (DirectoryStream<Path> files = Files.newDirectoryStream(game, "hs_err_pid*.log")) {
            for (Path file : files) {
                if (Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
                    return true;
                }
            }
        } catch (IOException ignored) {}
        return false;
    }

    // Redacting known token names would still expose arbitrary mod arguments and player messages.
    private static List<String> tail(Path file, Map<String, Long> markers, Map<String, Object> report) {
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
            return List.of();
        }
        try (FileChannel channel = FileChannel.open(file, StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS)) {
            ByteBuffer bytes = ByteBuffer.allocate(65536);
            channel.position(Math.max(0, channel.size() - bytes.capacity()));
            while (bytes.hasRemaining() && channel.read(bytes) > 0) {}
            List<String> lines = StandardCharsets.UTF_8.decode(bytes.flip()).toString().lines().toList();
            ArrayList<String> result = new ArrayList<String>();
            for (int i = 0; i < lines.size(); i++) {
                String line = lines.get(i);
                Matcher driver = DRIVER.matcher(line);
                if (driver.find()) {
                    report.put("vulkanVersion", driver.group(1));
                    report.put("gpuVendor", driver.group(2));
                    report.put("driverVersion", driver.group(3));
                }
                Matcher sdl = SDL.matcher(line);
                if (sdl.find()) {
                    report.put("sdlVersion", sdl.group(1));
                }
                Matcher marker = StartupMarkers.MARKER.matcher(line);
                boolean startup = marker.find();
                if (startup) {
                    markers.put(marker.group(1), Long.parseLong(marker.group(2)));
                }
                if (i < lines.size() - 20) {
                    continue;
                }
                result.add(startup ? marker.group(1) : category(line));
            }
            return result;
        } catch (IOException ignored) {
            return List.of();
        }
    }

    private static String category(String line) {
        Matcher event = EVENT.matcher(line);
        if (event.find()) {
            return event.group();
        }
        Matcher level = LEVEL.matcher(line);
        return level.find() ? level.group() : "[masked]";
    }
}
