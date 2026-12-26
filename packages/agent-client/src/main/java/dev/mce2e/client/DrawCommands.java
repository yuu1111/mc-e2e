package dev.mce2e.client;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.state.gui.BlitRenderState;
import net.minecraft.client.renderer.state.gui.ColoredRectangleRenderState;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.client.renderer.state.gui.TiledBlitRenderState;
import net.minecraft.resources.Identifier;

final class DrawCommands {
    static final int LIMIT = 512;
    private final List<Map<String, Object>> entries = new ArrayList<>();
    private ScreenRectangle viewport;
    private Identifier nextSprite;
    private boolean truncated;

    void begin(int width, int height) {
        entries.clear();
        nextSprite = null;
        truncated = false;
        viewport = new ScreenRectangle(0, 0, width, height);
    }

    void sprite(Identifier id) {
        if (nextSprite == null) nextSprite = id;
    }

    void add(GuiElementRenderState state) {
        Identifier sprite = nextSprite;
        nextSprite = null;
        if (truncated || state.bounds() == null) return;
        if (!(state instanceof ColoredRectangleRenderState || state instanceof BlitRenderState
                || state instanceof TiledBlitRenderState)) return;
        ScreenRectangle bounds = viewport.intersection(state.bounds());
        if (bounds == null) return;
        if (entries.size() >= LIMIT) {
            truncated = true;
            return;
        }
        var entry = new LinkedHashMap<String, Object>();
        entry.put("source", "inferred");
        entry.put("path", "draw/" + entries.size());
        entry.put("x", bounds.left());
        entry.put("y", bounds.top());
        entry.put("width", bounds.width());
        entry.put("height", bounds.height());
        if (state instanceof ColoredRectangleRenderState rect) {
            entry.put("kind", "rect");
            entry.put("color", rect.col1());
            entry.put("color2", rect.col2());
        } else if (state instanceof BlitRenderState blit) {
            blit(entry, sprite, blit.color(), blit.u0(), blit.u1(), blit.v0(), blit.v1());
        } else if (state instanceof TiledBlitRenderState tile) {
            blit(entry, sprite, tile.color(), tile.u0(), tile.u1(), tile.v0(), tile.v1());
            entry.put("tileWidth", tile.tileWidth());
            entry.put("tileHeight", tile.tileHeight());
        }
        entries.add(entry);
    }

    private static void blit(Map<String, Object> entry, Identifier sprite, int color,
                             float u0, float u1, float v0, float v1) {
        entry.put("kind", "sprite");
        entry.put("color", color);
        if (sprite != null) entry.put("sprite", sprite.toString());
        if (Float.isFinite(u0) && Float.isFinite(u1) && Float.isFinite(v0) && Float.isFinite(v1)) {
            entry.put("u0", u0);
            entry.put("u1", u1);
            entry.put("v0", v0);
            entry.put("v1", v1);
        }
    }

    List<Map<String, Object>> elements() {
        return List.copyOf(entries);
    }

    boolean truncated() {
        return truncated;
    }
}
