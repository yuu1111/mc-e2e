package dev.mce2e.runner.runtime;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class StartupMarkers {
    static final Pattern MARKER = Pattern.compile("mc-e2e startup: (client-jvm-start|client-mod-init|client-started|"
            + "first-frame|first-present|first-tick|resources-ready|server-jvm-start|server-mod-init|server-ready) ([0-9]{1,12}) ms after launch");

    private StartupMarkers() {}

    public static void read(Path logFile, Map<String, Long> timings) {
        if (logFile == null || !Files.isRegularFile(logFile)) {
            return;
        }
        try {
            for (String line : Files.readAllLines(logFile, StandardCharsets.UTF_8)) {
                Matcher matcher = MARKER.matcher(line);
                if (matcher.find()) {
                    timings.put(markerKey(matcher.group(1)), Long.parseLong(matcher.group(2)));
                }
            }
        } catch (IOException | NumberFormatException ignored) {
        }
    }

    private static String markerKey(String marker) {
        return switch (marker) {
            case "client-jvm-start" -> "clientJvmStartAfterLaunchMs";
            case "client-mod-init" -> "clientModInitAfterLaunchMs";
            case "client-started" -> "clientStartedAfterLaunchMs";
            case "first-frame" -> "firstFrameAfterLaunchMs";
            case "first-present" -> "firstPresentAfterLaunchMs";
            case "first-tick" -> "firstTickAfterLaunchMs";
            case "resources-ready" -> "resourcesReadyAfterLaunchMs";
            case "server-jvm-start" -> "serverJvmStartAfterLaunchMs";
            case "server-mod-init" -> "serverModInitAfterLaunchMs";
            case "server-ready" -> "serverReadyAfterLaunchMs";
            default -> marker;
        };
    }
}
