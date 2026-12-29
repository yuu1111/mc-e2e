package dev.mce2e.runner.drive;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce2e.runner.runtime.BridgeClient;
import java.io.IOException;
import java.util.concurrent.TimeUnit;

final class PageScan {
    private PageScan() {}

    static JsonObject count(BridgeClient client, String sprite, int timeout) throws IOException {
        long end = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeout);
        JsonArray counts = new JsonArray();
        JsonObject materials = new JsonObject();
        int gpu = 0;
        JsonObject next = new JsonObject();
        next.addProperty("op", "click");
        next.addProperty("center", true);
        next.addProperty("kind", "sprite");
        next.addProperty("sprite", sprite);
        JsonObject wait = new JsonObject();
        wait.addProperty("frames", 2);
        int pages = 1;
        int total = 0;
        String screen = null;
        for (int page = 1; page <= pages; page++) {
            JsonObject frame = client.postData("/infer", new JsonObject(), remaining(end));
            if (!frame.has("screen") || frame.get("drawTruncated").getAsBoolean()) {
                throw new IOException("Missing or truncated page " + page);
            }
            if (screen == null) {
                screen = frame.get("screen").getAsString();
            }
            if (!screen.equals(frame.get("screen").getAsString())) {
                throw new IOException("Screen changed");
            }
            int found = 0;
            int labels = 0;
            for (JsonElement element : frame.getAsJsonArray("elements")) {
                JsonObject e = element.getAsJsonObject();
                if (e.has("page")) {
                    labels++;
                    if (page == 1) {
                        pages = e.get("pages").getAsInt();
                    }
                    if (page != e.get("page").getAsInt() || pages != e.get("pages").getAsInt()) {
                        throw new IOException("Expected page " + page + "/" + pages);
                    }
                }
                if ("item".equals(e.get("kind").getAsString())) {
                    found++;
                }
                if ("gpu".equals(e.get("kind").getAsString())) {
                    gpu++;
                }
                if (e.has("material")) {
                    String key = e.get("material").getAsString();
                    materials.addProperty(key, materials.has(key) ? materials.get(key).getAsInt() + 1 : 1);
                }
            }
            if (labels != 1) {
                throw new IOException("Expected exactly one page label");
            }
            counts.add(found);
            total = Math.addExact(total, found);
            if (page < pages) {
                JsonObject click = client.postData("/infer", next, remaining(end));
                if (!click.get("success").getAsBoolean()) {
                    throw new IOException("Page turn: " + click.get("reason"));
                }
                wait.addProperty("timeoutMs", remaining(end));
                JsonObject waited = client.postData("/waitFrames", wait, remaining(end));
                if (!waited.has("success") || !waited.get("success").getAsBoolean()) {
                    throw new IOException("Page wait: " + (waited.has("reason")
                            ? waited.get("reason").getAsString() : "missing success"));
                }
            }
        }
        JsonObject result = new JsonObject();
        result.addProperty("pages", pages);
        result.addProperty("items", total);
        result.add("counts", counts);
        result.add("materials", materials);
        result.addProperty("gpu", gpu);
        return result;
    }

    private static long remaining(long end) throws IOException {
        long millis = TimeUnit.NANOSECONDS.toMillis(end - System.nanoTime());
        if (millis <= 0) {
            throw new IOException("Page scan timed out");
        }
        return millis;
    }
}
