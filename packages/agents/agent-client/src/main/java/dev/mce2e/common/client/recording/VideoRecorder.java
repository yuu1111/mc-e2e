package dev.mce2e.common.client.recording;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce2e.protocol.Protocol;
import dev.mce2e.protocol.http.BinaryResponse;
import dev.mce2e.protocol.http.BridgeException;
import dev.mce2e.protocol.http.BridgeHttpServer;
import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.locks.ReentrantLock;

public final class VideoRecorder {
    @FunctionalInterface
    public interface FrameSource {
        BinaryResponse capture(int settleFrames, boolean freezePanorama);
    }

    private final FrameSource screenshots;
    private final ReentrantLock lock = new ReentrantLock();
    private Recording active;

    private VideoRecorder(FrameSource screenshots) {
        this.screenshots = screenshots;
    }

    public static void register(BridgeHttpServer server, FrameSource screenshots) {
        server.register("POST", "/record", new VideoRecorder(screenshots)::handle);
    }

    private Object handle(JsonObject request) {
        if (!lock.tryLock()) {
            throw BridgeException.conflict("RECORD_BUSY", "Another recording request is running");
        }
        try {
            return switch (string(request, "mode")) {
                case "start" -> start(request);
                case "status" -> current().result(false);
                case "frames" -> frames(request);
                case "stop" -> stop();
                default -> throw invalid("mode must be start, frames or stop");
            };
        } catch (FileAlreadyExistsException e) {
            throw BridgeException.conflict("RECORD_EXISTS", "Video file already exists");
        } catch (IOException e) {
            throw BridgeException.internal("Could not write recording");
        } finally {
            lock.unlock();
        }
    }

    private Object start(JsonObject request) throws IOException {
        if (active != null) {
            throw BridgeException.conflict("RECORD_ACTIVE", "Recording already started");
        }
        String name = string(request, "name");
        if (!name.matches("[a-zA-Z0-9_-]+") || name.matches("(?i)CON|PRN|AUX|NUL|COM[1-9]|LPT[1-9]")) {
            throw invalid("Expected a non-reserved file name using letters, digits, _ or -");
        }
        int fps = request.has("fps") ? integer(request, "fps", 1, 60) : 10;
        String directory = System.getenv("MCE2E_VIDEO_DIR");
        if (directory == null || directory.isBlank()) {
            throw BridgeException.unavailable("RECORD_DISABLED", "MCE2E_VIDEO_DIR is not configured");
        }
        Path root = Files.createDirectories(Path.of(directory)).toRealPath();
        Path target = root.resolve(name + ".avi");
        if (Files.exists(target, LinkOption.NOFOLLOW_LINKS)) {
            throw new FileAlreadyExistsException(name);
        }
        Path temp = Files.createTempFile(root, "record-", ".part");
        try {
            active = new Recording(target, temp, fps, new MjpegAvi(temp), new ArrayList<>());
            return active.result(false);
        } finally {
            if (active == null) {
                Files.deleteIfExists(temp);
            }
        }
    }

    private Recording current() {
        if (active == null) {
            throw BridgeException.conflict("RECORD_INACTIVE", "No recording in progress");
        }
        return active;
    }

    private Object frames(JsonObject request) throws IOException {
        Recording recording = current();
        int count = integer(request, "frames", 1, 120);
        if (recording.hashes.size() + count > 600) {
            throw invalid("Recording cannot exceed 600 frames");
        }
        int settle = request.has("settleFrames")
                ? integer(request, "settleFrames", 0, Protocol.MAX_SETTLE_FRAMES) : 1;
        JsonElement freeze = request.get("freezePanorama");
        if (freeze != null && !(freeze.isJsonPrimitive() && freeze.getAsJsonPrimitive().isBoolean())) {
            throw invalid("freezePanorama must be boolean");
        }
        boolean complete = false;
        try {
            for (int i = 0; i < count; i++) {
                BinaryResponse capture = screenshots.capture(settle, freeze != null && freeze.getAsBoolean());
                recording.video.append(capture.data());
                recording.hashes.add(capture.headers().get("X-Mce2e-Sha256"));
            }
            complete = true;
            return recording.result(false);
        } finally {
            if (!complete) {
                active = null;
                recording.close();
            }
        }
    }

    private Object stop() throws IOException {
        Recording recording = current();
        active = null;
        try (recording) {
            if (recording.hashes.isEmpty()) {
                throw invalid("Cannot save an empty recording");
            }
            recording.video.finish(recording.fps);
            recording.video.close();
            Files.move(recording.temp, recording.target);
            return recording.result(true);
        }
    }

    private record Recording(Path target, Path temp, int fps, MjpegAvi video, List<String> hashes)
            implements AutoCloseable {
        Map<String, Object> result(boolean finished) {
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("success", true);
            data.put("frames", hashes.size());
            data.put("fps", fps);
            data.put("file", target.getFileName().toString());
            if (!hashes.isEmpty()) {
                data.put("width", video.width());
                data.put("height", video.height());
            }
            if (finished) {
                data.put("frameHashes", hashes);
            }
            return data;
        }

        @Override
        public void close() throws IOException {
            try {
                video.close();
            } finally {
                Files.deleteIfExists(temp);
            }
        }
    }

    private static String string(JsonObject request, String field) {
        JsonElement value = request.get(field);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
            throw invalid(field + " must be a string");
        }
        return value.getAsString();
    }

    private static int integer(JsonObject request, String field, int min, int max) {
        JsonElement value = request.get(field);
        if (value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber()) {
            try {
                int number = Integer.parseInt(value.getAsString());
                if (number >= min && number <= max) {
                    return number;
                }
            } catch (NumberFormatException ignored) {
            }
        }
        throw invalid(field + " must be an integer in " + min + ".." + max);
    }

    private static BridgeException invalid(String message) {
        return BridgeException.badRequest(Protocol.INVALID_REQUEST, message);
    }
}
