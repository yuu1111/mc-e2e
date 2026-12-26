package dev.mce2e.scenario;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.google.gson.JsonSyntaxException;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import java.io.IOException;
import java.io.StringReader;

public final class ObservationJson {
    private ObservationJson() {}

    public static JsonElement parse(String json) {
        try (var reader = new JsonReader(new StringReader(json))) {
            // Gson defaults to 255, too shallow for 256 NBT levels inside a response or a scenario expectation.
            reader.setNestingLimit(256 + 16);
            var value = JsonParser.parseReader(reader);
            if (reader.peek() != JsonToken.END_DOCUMENT) throw new JsonSyntaxException("Trailing JSON data");
            return value;
        } catch (IOException e) {
            throw new JsonSyntaxException(e);
        }
    }
}
