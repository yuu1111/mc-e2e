package dev.mce2e.game.client.v1_21_1_game;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mce2e.protocol.Protocol;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

final class GameplayHttp {
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(2))
            .build();

    private GameplayHttp() {}

    static JsonObject post(int port, String token, JsonObject body) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://" + Protocol.HOST + ":" + port + "/gameplay"))
                .header(Protocol.AUTH_HEADER, Protocol.AUTH_PREFIX + token)
                .header("Content-Type", "application/json")
                .timeout(Duration.ofMillis(Protocol.SERVER_TIMEOUT_MS))
                .POST(HttpRequest.BodyPublishers.ofString(body.toString())).build();
        HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
        return ServerActions.unwrap(response.statusCode(), new JsonParser().parse(response.body()).getAsJsonObject());
    }
}
