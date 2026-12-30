package dev.mce2e.protocol.http;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import dev.mce2e.protocol.Api;
import dev.mce2e.protocol.Protocol;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

public final class BridgeHttpServer {
    private static final System.Logger LOG = System.getLogger("mce2e.bridge");
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    private static final Gson PRETTY_GSON = new GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create();

    private final BridgeSettings settings;
    private final String modId;
    private final String modVersion;
    private final Map<Route, BridgeHandler> routes = new ConcurrentHashMap<>();
    private final AtomicBoolean stopped = new AtomicBoolean();
    private final Semaphore streams = new Semaphore(4);
    private final ExecutorService streaming = StreamThreads.workers();
    private final ScheduledThreadPoolExecutor deadlines = new ScheduledThreadPoolExecutor(1,
            StreamThreads.timer());
    private HttpServer server;
    private ExecutorService executor;
    private Thread shutdownHook;
    private volatile int actualPort = -1;

    public BridgeHttpServer(BridgeSettings settings, String modId, String modVersion) {
        this.settings = settings;
        this.modId = modId;
        this.modVersion = modVersion;
        deadlines.setRemoveOnCancelPolicy(true);
        register("GET", "/health", body -> new Api.Health("ok", Protocol.VERSION, settings.side(), modId, modVersion));
    }

    public void register(String method, String path, BridgeHandler handler) {
        Route route = new Route(method.toUpperCase(Locale.ROOT), path);
        if (routes.putIfAbsent(route, handler) != null) {
            throw new IllegalStateException("Duplicate bridge route: " + route);
        }
    }

    public int start() throws IOException {
        InetAddress loopback = InetAddress.getByAddress(new byte[] {127, 0, 0, 1});
        server = HttpServer.create(new InetSocketAddress(loopback, settings.port()), 0);
        executor = Executors.newFixedThreadPool(2, runnable -> {
            Thread thread = new Thread(runnable, "mce2e-http-" + settings.side());
            thread.setDaemon(true);
            return thread;
        });
        server.setExecutor(executor);
        server.createContext("/", this::handle);
        server.start();
        actualPort = server.getAddress().getPort();
        writeDiscoveryFile();
        shutdownHook = new Thread(this::stop, "mce2e-bridge-shutdown-" + settings.side());
        Runtime.getRuntime().addShutdownHook(shutdownHook);
        return actualPort;
    }

    public int port() {
        return actualPort;
    }

    public Path discoveryFile() {
        return settings.discoveryFile();
    }

    public void stop() {
        if (!stopped.compareAndSet(false, true)) {
            return;
        }
        if (shutdownHook != null && Thread.currentThread() != shutdownHook) {
            try {
                Runtime.getRuntime().removeShutdownHook(shutdownHook);
            } catch (IllegalStateException ignored) {
            }
        }
        if (server != null) {
            server.stop("server".equals(settings.side()) ? 1 : 0);
        }
        if (executor != null) {
            executor.shutdownNow();
        }
        streaming.shutdownNow();
        deadlines.shutdownNow();
        deleteDiscoveryFileIfOwned();
    }

    private void handle(HttpExchange exchange) throws IOException {
        boolean handedOff = false;
        try {
            if (!isAuthorized(exchange)) {
                sendError(exchange, BridgeException.unauthorized());
                return;
            }
            String method = exchange.getRequestMethod().toUpperCase(Locale.ROOT);
            String path = exchange.getRequestURI().getPath();
            BridgeHandler handler = routes.get(new Route(method, path));
            if (handler == null) {
                boolean pathExists = routes.keySet().stream().anyMatch(route -> route.path().equals(path));
                sendError(exchange, pathExists
                        ? BridgeException.methodNotAllowed()
                        : BridgeException.notFound(Protocol.NOT_FOUND, "Unknown endpoint"));
                return;
            }
            JsonObject request = readJsonBody(exchange, method);
            Object result = handler.handle(request);
            if (result instanceof NdjsonResponse stream) {
                if (!streams.tryAcquire()) {
                    throw BridgeException.unavailable("STREAM_LIMIT", "Too many open streams");
                }
                try {
                    streaming.execute(() -> {
                        try {
                            sendStream(exchange, stream);
                        } finally {
                            streams.release();
                        }
                    });
                    handedOff = true;
                } finally {
                    if (!handedOff) {
                        streams.release();
                    }
                }
            } else if (result instanceof BinaryResponse binary) {
                sendBinary(exchange, 200, binary);
            } else {
                sendJson(exchange, 200, new Api.Success(true, result));
            }
        } catch (BridgeException e) {
            sendError(exchange, e);
        } catch (JsonParseException e) {
            sendError(exchange, BridgeException.badRequest(Protocol.INVALID_REQUEST, "Request body must be a JSON object"));
        } catch (Throwable t) {
            LOG.log(System.Logger.Level.ERROR, "Unhandled error in " + settings.side() + " bridge", t);
            sendError(exchange, BridgeException.internal("Internal bridge error"));
        } finally {
            if (!handedOff) {
                exchange.close();
            }
        }
    }

    private void sendStream(HttpExchange exchange, NdjsonResponse stream) {
        Thread current = Thread.currentThread();
        ScheduledFuture<?> timer = deadlines.schedule(current::interrupt, stream.durationMs() + 2000, TimeUnit.MILLISECONDS);
        try {
            exchange.getResponseHeaders().set("Content-Type", "application/x-ndjson; charset=utf-8");
            exchange.getResponseHeaders().set("Cache-Control", "no-store");
            exchange.sendResponseHeaders(200, 0);
            stream.write(exchange.getResponseBody());
        } catch (IOException | InterruptedException disconnected) {
            // A closed client cannot receive a second, JSON error response.
        } finally {
            exchange.close();
            timer.cancel(false);
        }
    }

    private boolean isAuthorized(HttpExchange exchange) {
        String header = exchange.getRequestHeaders().getFirst(Protocol.AUTH_HEADER);
        if (header == null || !header.startsWith(Protocol.AUTH_PREFIX)) {
            return false;
        }
        byte[] supplied = header.substring(Protocol.AUTH_PREFIX.length()).getBytes(StandardCharsets.UTF_8);
        byte[] expected = settings.token().getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(supplied, expected);
    }

    private JsonObject readJsonBody(HttpExchange exchange, String method) throws IOException {
        if (!"POST".equals(method)) {
            return new JsonObject();
        }
        String contentLength = exchange.getRequestHeaders().getFirst("Content-Length");
        if (contentLength != null) {
            try {
                if (Long.parseLong(contentLength) > Protocol.MAX_BODY_BYTES) {
                    throw BridgeException.payloadTooLarge();
                }
            } catch (NumberFormatException ignored) {
            }
        }
        byte[] body = readLimited(exchange.getRequestBody(), Protocol.MAX_BODY_BYTES);
        if (body.length == 0) {
            return new JsonObject();
        }
        String text = new String(body, StandardCharsets.UTF_8).trim();
        if (text.isEmpty()) {
            return new JsonObject();
        }
        JsonElement element = new JsonParser().parse(text);
        if (!element.isJsonObject()) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Request body must be a JSON object");
        }
        return element.getAsJsonObject();
    }

    private static byte[] readLimited(InputStream input, int limit) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int total = 0;
        while (true) {
            int read = input.read(buffer);
            if (read < 0) {
                break;
            }
            total += read;
            if (total > limit) {
                throw BridgeException.payloadTooLarge();
            }
            output.write(buffer, 0, read);
        }
        return output.toByteArray();
    }

    private void sendError(HttpExchange exchange, BridgeException e) throws IOException {
        Api.Failure failure = new Api.Failure(false, new Api.Error(e.code(), e.getMessage(), e.details()));
        sendJson(exchange, e.httpStatus(), failure);
    }

    private void sendJson(HttpExchange exchange, int status, Object payload) throws IOException {
        byte[] bytes = GSON.toJson(payload).getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(bytes);
        }
    }

    private void sendBinary(HttpExchange exchange, int status, BinaryResponse response) throws IOException {
        exchange.getResponseHeaders().set("Content-Type", response.contentType());
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        for (Map.Entry<String, String> header : response.headers().entrySet()) {
            exchange.getResponseHeaders().set(header.getKey(), header.getValue());
        }
        byte[] bytes = response.data();
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(bytes);
        }
    }

    private void writeDiscoveryFile() throws IOException {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("protocolVersion", Protocol.VERSION);
        data.put("side", settings.side());
        data.put("modId", modId);
        data.put("modVersion", modVersion);
        data.put("host", Protocol.HOST);
        data.put("port", actualPort);
        data.put("token", settings.token());
        data.put("pid", ProcessHandle.current().pid());
        data.put("startedAt", Instant.now().toString());
        Path file = settings.discoveryFile().toAbsolutePath();
        Path parent = file.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Path temp = file.resolveSibling(file.getFileName().toString() + ".tmp");
        Files.writeString(temp, PRETTY_GSON.toJson(data) + System.lineSeparator(), StandardCharsets.UTF_8,
                StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE);
        restrictToOwner(temp);
        try {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static void restrictToOwner(Path file) {
        try {
            Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rw-------"));
            return;
        } catch (UnsupportedOperationException | IOException ignored) {
        }
        try {
            File permissions = file.toFile();
            permissions.setReadable(false, false);
            permissions.setReadable(true, true);
            permissions.setWritable(false, false);
            permissions.setWritable(true, true);
        } catch (RuntimeException ignored) {
        }
    }

    private void deleteDiscoveryFileIfOwned() {
        Path file = settings.discoveryFile();
        try {
            if (!Files.exists(file)) {
                return;
            }
            JsonElement root = new JsonParser().parse(Files.readString(file, StandardCharsets.UTF_8));
            if (root.isJsonObject()) {
                JsonObject object = root.getAsJsonObject();
                if (object.has("token") && settings.token().equals(object.get("token").getAsString())) {
                    Files.deleteIfExists(file);
                }
            }
        } catch (Exception e) {
            LOG.log(System.Logger.Level.DEBUG, "Could not remove bridge discovery file", e);
        }
    }

    private record Route(String method, String path) {}
}
