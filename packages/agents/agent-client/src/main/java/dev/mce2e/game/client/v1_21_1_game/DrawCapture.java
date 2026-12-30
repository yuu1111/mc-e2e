package dev.mce2e.game.client.v1_21_1_game;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix4fc;
import org.joml.Vector3f;

public final class DrawCapture {
    private static final Pattern PAGE = Pattern.compile("([1-9][0-9]{0,8})/([1-9][0-9]{0,8})");
    private static final List<Map<String, Object>> entries = new ArrayList<>();
    private static Screen owner;
    private static boolean recording;
    private static boolean truncated;

    private DrawCapture() {}

    public static void begin(Screen screen) {
        entries.clear();
        recording = screen != null;
        owner = screen;
        truncated = false;
    }

    public static void finish() {
        recording = false;
    }

    static List<Map<String, Object>> elements(Screen screen) {
        return owner == screen ? entries : List.of();
    }

    static boolean truncated(Screen screen) {
        return owner == screen && truncated;
    }

    public static boolean active() {
        return recording && !truncated;
    }

    public static String string(FormattedCharSequence sequence) {
        StringBuilder result = new StringBuilder();
        sequence.accept((i, style, codepoint) -> {
            result.appendCodePoint(codepoint);
            return true;
        });
        return result.toString();
    }

    public static void text(Matrix4fc pose, String kind, String text, int x, int y, int w, int h) {
        if (text.isEmpty()) {
            return;
        }
        Map<String, Object> entry = add(pose, kind, x, y, w, h);
        if (entry == null) {
            return;
        }
        entry.put("text", text);
        Matcher page = PAGE.matcher(text);
        if (page.matches() && Integer.parseInt(page.group(1)) <= Integer.parseInt(page.group(2))) {
            entry.put("page", Integer.parseInt(page.group(1)));
            entry.put("pages", Integer.parseInt(page.group(2)));
        }
    }

    public static Map<String, Object> add(Matrix4fc pose, String kind, int x, int y, int w, int h) {
        if (!active()) {
            return null;
        }
        if (entries.size() >= 8192) {
            truncated = true;
            return null;
        }
        Vector3f a = pose.transformPosition(x, y, 0, new Vector3f());
        Vector3f b = pose.transformPosition(x + w, y + h, 0, new Vector3f());
        return bounds(kind, a.x, a.y, b.x, b.y);
    }

    private static Map<String, Object> bounds(String kind, float x1, float y1, float x2, float y2) {
        LinkedHashMap<String, Object> entry = new LinkedHashMap<String, Object>();
        entry.put("source", "inferred");
        entry.put("kind", kind);
        entry.put("path", "draw/" + entries.size());
        entry.put("x", Math.round(Math.min(x1, x2)));
        entry.put("y", Math.round(Math.min(y1, y2)));
        entry.put("width", Math.round(Math.abs(x1 - x2)));
        entry.put("height", Math.round(Math.abs(y1 - y2)));
        entries.add(entry);
        return entry;
    }
}
