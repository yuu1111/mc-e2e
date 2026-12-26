package dev.mce2e.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix3x2fc;
import org.joml.Vector2f;

public final class RenderCapture {
    private static Screen owner;
    private static final List<Map<String, Object>> lines = new ArrayList<>();
    private static boolean collecting;
    private static int tooltipDepth;

    private RenderCapture() {}

    public static List<Map<String, Object>> elements(Screen screen) {
        return screen != null && screen == owner && !collecting ? List.copyOf(lines) : List.of();
    }

    public static void begin(Screen screen) {
        owner = screen;
        lines.clear();
        tooltipDepth = 0;
        collecting = screen != null;
    }

    public static void end() {
        collecting = false;
    }

    public static void tooltip(boolean entering) {
        if (collecting) tooltipDepth += entering ? 1 : -1;
    }

    public static void capture(FormattedCharSequence text, Matrix3x2fc pose, int x, int y, ScreenRectangle bounds) {
        if (!collecting || bounds == null || bounds.right() <= 0 || bounds.bottom() <= 0
                || bounds.left() >= owner.width || bounds.top() >= owner.height) return;
        StringBuilder value = new StringBuilder();
        text.accept((index, style, codePoint) -> {
            value.appendCodePoint(codePoint);
            return true;
        });
        if (value.isEmpty()) return;
        Vector2f origin = pose.transformPosition(x, y, new Vector2f());
        lines.add(Map.of("kind", tooltipDepth > 0 ? "tooltip" : "text", "text", value.toString(),
                "x", Math.round(origin.x), "y", Math.round(origin.y), "source", "inferred"));
    }
}
