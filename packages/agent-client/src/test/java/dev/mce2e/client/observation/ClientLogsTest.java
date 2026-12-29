package dev.mce2e.client.observation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ClientLogsTest {
    @Test
    void rawPreservesMessagesWithoutChangingDiagnosticDefaults(@TempDir Path temp) throws Exception {
        Path log = temp.resolve("latest.log");
        String message = "tokenizer /example " + "試".repeat(1200);
        Files.writeString(log, ("[00:00] [main/INFO] [test/]: " + message + "\n").repeat(201));
        var args = JsonParser.parseString("{limit:201}").getAsJsonObject();
        var entries = ClientLogs.read(log, args, mod -> logger -> false).getAsJsonArray("entries");
        assertEquals(201, entries.size());
        assertEquals("[redacted]", entries.get(0).getAsJsonObject().get("message").getAsString());
        args.addProperty("raw", true);
        assertEquals(message, ClientLogs.read(log, args, mod -> logger -> false).getAsJsonArray("entries").get(0)
                .getAsJsonObject().get("message").getAsString());
    }
}
