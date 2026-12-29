package dev.mce2e.runner.drive;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpServer;
import dev.mce2e.runner.runtime.BridgeClient;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DriveStreamTest {
    @TempDir Path root;
    private HttpServer server;

    @AfterEach
    void stop() {
        if (server != null) server.stop(0);
    }

    private JsonObject object(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    private BridgeClient serve(int connections, boolean sendEnd) throws IOException {
        return serve(connections, sendEnd, 1);
    }

    private BridgeClient serve(int connections, boolean sendEnd, int logAdvance) throws IOException {
        var opened = new CountDownLatch(connections);
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(Thread::startVirtualThread);
        server.createContext("/stream", exchange -> {
            try (exchange) {
                if (!"Bearer token".equals(exchange.getRequestHeaders().getFirst("Authorization"))) {
                    exchange.sendResponseHeaders(401, -1);
                    return;
                }
                var request = object(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                boolean logs = request.get("source").getAsString().equals("logs");
                opened.countDown();
                if (!opened.await(3, TimeUnit.SECONDS)) {
                    exchange.sendResponseHeaders(408, -1);
                    return;
                }
                exchange.getResponseHeaders().set("Content-Type", "application/x-ndjson");
                exchange.sendResponseHeaders(200, 0);
                var entry = logs ? object("{kind:log,level:INFO,message:観測}") : object("{kind:event,type:changed,data:{value:7}}");
                entry.addProperty("timeMs", 1700000000000L);
                entry.addProperty("seq", request.get("after").getAsLong() + (logs ? logAdvance : 3));
                var writer = exchange.getResponseBody();
                if (!logs) writer.write((object("{kind:dropped,count:2,seq:2}") + "\n").getBytes(StandardCharsets.UTF_8));
                writer.write((entry + "\n").getBytes(StandardCharsets.UTF_8));
                writer.flush();
                if (sendEnd) {
                    var end = object("{kind:end}");
                    end.add("seq", entry.get("seq"));
                    writer.write((end + "\n").getBytes(StandardCharsets.UTF_8));
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        server.start();
        return new BridgeClient(root.resolve("test.json"), "client", server.getAddress().getPort(), "token");
    }

    @Test
    void concurrentSubscriptionsKeepSeparateCursorsAndWriteDroppedMarkers() throws Exception {
        var client = serve(3, true);
        var args = object("{out:trace.json}");
        var result = DriveStream.execute(args, client, client, root, 4000);
        assertEquals(5, result.get("records").getAsInt());
        assertEquals(object("{next:3,dropped:2,count:1}"), result.get("client"));
        assertEquals(result.get("client"), result.get("server"));
        assertEquals(object("{next:1,dropped:0,count:1}"), result.get("logs"));
        var rows = object(Files.readString(root.resolve("trace.json"))).getAsJsonArray("traceEvents");
        assertEquals(5, rows.size());
        var log = rows.asList().stream().map(e -> e.getAsJsonObject())
                .filter(e -> e.get("cat").getAsString().equals("logs")).findFirst().orElseThrow();
        assertEquals(1700000000000000L, log.get("ts").getAsLong());
        assertEquals("観測", log.getAsJsonObject("args").get("message").getAsString());
        assertThrows(FileAlreadyExistsException.class, () -> DriveStream.execute(args, client, client, root, 1000));
    }

    @Test
    void missingLogWithoutDroppedMarkerRejectsTheTrace() throws Exception {
        var client = serve(1, true, 2);
        var args = object("{source:logs,out:gap.json}");
        var failure = assertThrows(IOException.class, () -> DriveStream.execute(args, client, null, root, 1000));
        assertTrue(failure.getMessage().contains("sequence"));
    }

    @Test
    void missingEndFailsButLeavesAReadablePartialTraceAfterTheRequestedCursor() throws Exception {
        var client = serve(1, false);
        var args = object("{source:logs,after:10,out:partial.json}");
        var failure = assertThrows(IOException.class, () -> DriveStream.execute(args, client, null, root, 1000));
        assertTrue(failure.getMessage().contains("before end"));
        var rows = object(Files.readString(root.resolve("partial.json"))).getAsJsonArray("traceEvents");
        assertEquals(11, rows.get(0).getAsJsonObject().getAsJsonObject("args").get("seq").getAsInt());
    }
}
