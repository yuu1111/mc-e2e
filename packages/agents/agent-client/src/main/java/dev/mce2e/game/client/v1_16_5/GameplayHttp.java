package dev.mce2e.game.client.v1_16_5;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mce2e.protocol.Protocol;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.Proxy;
import java.net.URL;
import java.nio.charset.StandardCharsets;

final class GameplayHttp {
    private GameplayHttp() {}

    static JsonObject post(int port, String token, JsonObject body) throws IOException, InterruptedException {
        if (Thread.interrupted()) {
            throw new InterruptedException();
        }
        URL url = new URL("http", Protocol.HOST, port, "/gameplay");
        HttpURLConnection connection = (HttpURLConnection) url.openConnection(Proxy.NO_PROXY);
        try {
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(2_000);
            connection.setReadTimeout(Math.toIntExact(Protocol.SERVER_TIMEOUT_MS));
            connection.setRequestMethod("POST");
            connection.setRequestProperty(Protocol.AUTH_HEADER, Protocol.AUTH_PREFIX + token);
            connection.setRequestProperty("Content-Type", "application/json");
            connection.setDoOutput(true);
            byte[] bytes = body.toString().getBytes(StandardCharsets.UTF_8);
            connection.setFixedLengthStreamingMode(bytes.length);
            try (OutputStream out = connection.getOutputStream()) {
                out.write(bytes);
            }
            int status = connection.getResponseCode();
            InputStream stream = status >= 400 ? connection.getErrorStream() : connection.getInputStream();
            if (stream == null) {
                return ServerActions.unwrap(status, new JsonObject());
            }
            try (InputStreamReader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                return ServerActions.unwrap(status, new JsonParser().parse(reader).getAsJsonObject());
            }
        } finally {
            connection.disconnect();
        }
    }
}
