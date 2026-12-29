package dev.mce2e.runner.drive;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonPrimitive;
import com.google.gson.Strictness;
import com.google.gson.reflect.TypeToken;
import dev.mce2e.protocol.Protocol;
import dev.mce2e.runner.runtime.GameRuntime;
import java.io.IOException;
import java.lang.ProcessHandle.Info;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

final class DriveOwnership {
    private static final Gson JSON = new GsonBuilder().setStrictness(Strictness.STRICT).create();
    private static final TypeToken<Map<String, JsonPrimitive>> FIELDS = new TypeToken<>() {};

    private DriveOwnership() {}

    static void save(Path gameDir, String side, Process process, int port, String token) throws IOException {
        Path owner = ownerFile(gameDir, side);
        ProcessHandle handle = process.toHandle();
        if (handle.parent().filter(ProcessHandle.current()::equals).isEmpty()) {
            throw refused();
        }
        Map<String, JsonPrimitive> identity = identity(gameDir, side, handle, port, token);
        Path executable = Path.of(identity.get("command").getAsString());
        Path launcher = GameRuntime.selected().javaExecutable(System.getenv());
        if (!Files.isSameFile(executable, launcher)) {
            throw refused();
        }
        Files.writeString(owner, JSON.toJson(identity), StandardOpenOption.CREATE_NEW);
    }

    static void force(Path gameDir, String side) throws IOException {
        Path owner = ownerFile(gameDir, side);
        Path discovery = gameDir.resolve(side.equals("client") ? Protocol.CLIENT_DISCOVERY_FILE : Protocol.SERVER_DISCOVERY_FILE);
        ProcessHandle process;
        try {
            Map<String, JsonPrimitive> saved = JSON.fromJson(Files.readString(owner), FIELDS);
            Map<String, JsonPrimitive> info = JSON.fromJson(Files.readString(discovery), FIELDS);
            if (!new JsonPrimitive(Protocol.VERSION).equals(info.get("protocolVersion"))
                    || !new JsonPrimitive(Protocol.HOST).equals(info.get("host"))
                    || !new JsonPrimitive(side).equals(info.get("side"))
                    || !info.get("token").isString() || !info.get("startedAt").isString()) {
                throw refused();
            }
            long pid = Long.parseLong(info.get("pid").toString());
            int port = Integer.parseInt(info.get("port").toString());
            process = ProcessHandle.of(pid).orElseThrow(DriveOwnership::refused);
            Map<String, JsonPrimitive> current = identity(gameDir, side, process, port, info.get("token").getAsString());
            Instant started = Instant.parse(info.get("startedAt").getAsString());
            if (!current.equals(saved) || started.isBefore(Instant.parse(current.get("startInstant").getAsString()))
                    || started.isAfter(Instant.now())) {
                throw refused();
            }
        } catch (RuntimeException invalid) {
            throw refused();
        }
        if (!process.destroyForcibly()) {
            throw refused();
        }
        try {
            process.onExit().get(30, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Shutdown wait interrupted", e);
        } catch (ExecutionException | TimeoutException e) {
            throw new IOException("Could not confirm JVM exit within 30 seconds", e);
        }
    }

    private static Path ownerFile(Path gameDir, String side) throws IOException {
        if (!"client".equals(side) && !"server".equals(side)) {
            throw refused();
        }
        return gameDir.resolve("mce2e-" + side + "-owner.json");
    }

    private static Map<String, JsonPrimitive> identity(Path dir, String side, ProcessHandle process, int port, String token)
            throws IOException {
        if (process.pid() == ProcessHandle.current().pid() || !process.isAlive()
                || port < 1 || port > 65535 || token == null || token.isBlank()) {
            throw refused();
        }
        Info info = process.info();
        Path command = Path.of(info.command().orElseThrow(DriveOwnership::refused)).toRealPath();
        String name = command.getFileName().toString();
        if (!name.equals("java") && !name.equalsIgnoreCase("java.exe")) {
            throw refused();
        }
        return Map.of(
                "gameDir", new JsonPrimitive(dir.toRealPath().toString()),
                "side", new JsonPrimitive(side),
                "command", new JsonPrimitive(command.toString()),
                "pid", new JsonPrimitive(Long.toString(process.pid())),
                "startInstant", new JsonPrimitive(info.startInstant().orElseThrow(DriveOwnership::refused).toString()),
                "port", new JsonPrimitive(Integer.toString(port)),
                "tokenSha256", new JsonPrimitive(hash(token)));
    }

    private static String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new AssertionError(e);
        }
    }

    private static IOException refused() {
        return new IOException("Refusing forced stop: cannot verify ownership of the drive JVM");
    }
}
