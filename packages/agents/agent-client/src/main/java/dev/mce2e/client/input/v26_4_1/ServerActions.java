package dev.mce2e.client.input.v26_4_1;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mce2e.protocol.Protocol;
import dev.mce2e.protocol.execution.MainThreadExecutor;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import net.minecraft.client.Minecraft;

public final class ServerActions {
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(2))
            .build();

    private ServerActions() {}

    public static JsonObject navigate(JsonObject body, MainThreadExecutor mainThread) {
        JsonObject result = Navigation.go(body);
        if (!result.get("success").getAsBoolean()) {
            return result;
        }
        JsonObject query = new JsonObject();
        query.addProperty("action", "position");
        long deadline = System.nanoTime() + 1_000_000_000L;
        do {
            JsonObject pos = send(query, mainThread);
            result.add("server", pos);
            if (!pos.get("success").getAsBoolean()) {
                break;
            }
            if (pos.get("grounded").getAsBoolean()
                    && Math.floor(pos.get("x").getAsDouble()) == body.get("x").getAsInt()
                    && Math.floor(pos.get("y").getAsDouble()) == body.get("y").getAsInt()
                    && Math.floor(pos.get("z").getAsDouble()) == body.get("z").getAsInt()) {
                result.addProperty("serverConfirmed", true);
                return result;
            }
            try {
                Thread.sleep(50);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        } while (System.nanoTime() < deadline);
        result.addProperty("success", false);
        result.addProperty("serverConfirmed", false);
        result.addProperty("reason", "server_unconfirmed");
        return result;
    }

    public static JsonObject send(JsonObject body, MainThreadExecutor mainThread) {
        String blocked = mainThread.call(() -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null || mc.player == null) {
                return "not_in_world";
            }
            if (mc.gui.screen() != null) {
                return "screen_open";
            }
            return null;
        });
        if (blocked != null) {
            return failure(blocked);
        }
        String token = System.getenv(Protocol.ENV_SERVER_PREFIX + "_TOKEN");
        int port;
        try {
            port = Integer.parseInt(System.getenv(Protocol.ENV_SERVER_PREFIX + "_PORT"));
            if (port == 0 && token != null && !token.isBlank()) {
                JsonObject data = JsonParser.parseString(Files.readString(Path.of(Protocol.SERVER_DISCOVERY_FILE))).getAsJsonObject();
                if (data.get("pid").getAsLong() != ProcessHandle.current().pid()
                        || !Protocol.VERSION.equals(data.get("protocolVersion").getAsString())
                        || !Protocol.HOST.equals(data.get("host").getAsString())
                        || !"server".equals(data.get("side").getAsString())
                        || !token.equals(data.get("token").getAsString())) {
                    return failure("server_bridge_not_configured");
                }
                port = data.get("port").getAsInt();
            }
        } catch (IOException | RuntimeException e) {
            return failure("server_bridge_not_configured");
        }
        if (port < 1 || port > 65535 || token == null || token.isBlank()) {
            return failure("server_bridge_not_configured");
        }
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://" + Protocol.HOST + ":" + port + "/gameplay"))
                .header(Protocol.AUTH_HEADER, Protocol.AUTH_PREFIX + token)
                .header("Content-Type", "application/json")
                .timeout(Duration.ofMillis(Protocol.SERVER_TIMEOUT_MS))
                .POST(HttpRequest.BodyPublishers.ofString(body.toString())).build();
        try {
            HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
            JsonObject envelope = JsonParser.parseString(response.body()).getAsJsonObject();
            if (response.statusCode() == 200 && envelope.has("data")) {
                return envelope.getAsJsonObject("data");
            }
            if (envelope.has("error")) {
                return failure(envelope.getAsJsonObject("error").get("message").getAsString());
            }
            return failure("server_http_" + response.statusCode());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return failure("interrupted");
        } catch (IOException | RuntimeException e) {
            return failure("server_bridge_unavailable: " + e.getClass().getSimpleName());
        }
    }

    private static JsonObject failure(String reason) {
        JsonObject result = new JsonObject();
        result.addProperty("success", false);
        result.addProperty("reason", reason);
        return result;
    }
}
