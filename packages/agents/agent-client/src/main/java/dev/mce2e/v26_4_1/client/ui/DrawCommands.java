package dev.mce2e.v26_4_1.client.ui;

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
import org.joml.Matrix3x2fc;

final class DrawCommands {
    static final int LIMIT = 8192;
    private final List<Map<String, Object>> entries = new ArrayList<>();
    private ScreenRectangle viewport;
    private Identifier nextSprite;
    private Identifier fluid;
    private Identifier stillSprite;
    private Map<String, Object> background;
    private int cell;
    private final Map<Identifier, Row> rows = new LinkedHashMap<>();

    private record Row(int left, int right, int y, int width, int height, int index) {
        boolean continuesAt(ScreenRectangle next) {
            return next.width() == width && next.height() == height
                    && ((next.left() == right && next.top() == y)
                    || (next.left() == left && next.top() == y + height));
        }
    }
    private boolean truncated;

    void begin(int width, int height) {
        entries.clear();
        rows.clear();
        background = null;
        nextSprite = null;
        fluid = null;
        stillSprite = null;
        truncated = false;
        viewport = new ScreenRectangle(0, 0, width, height);
    }

    void sprite(Identifier id) {
        if (nextSprite == null) {
            nextSprite = id;
        }
    }

    void fluid(Identifier id, Identifier sprite) {
        fluid = id;
        stillSprite = sprite;
    }

    void add(GuiElementRenderState state) {
        Identifier sprite = nextSprite;
        nextSprite = null;
        Identifier candidate = sprite != null && sprite.equals(stillSprite) ? fluid : null;
        fluid = null;
        stillSprite = null;
        if (truncated || state.bounds() == null) {
            return;
        }
        Map<String, Object> entry = entry(state.bounds());
        if (entry == null) {
            return;
        }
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
            if (sprite != null) {
                material(entry, sprite, candidate);
            }
        } else {
            entry.put("kind", "gpu");
            entry.put("type", state.getClass().getName());
        }
        if (sprite != null) {
            Row previous = rows.get(sprite);
            ScreenRectangle bounds = state.bounds();
            boolean adjacent = previous != null && previous.continuesAt(bounds);
            boolean consecutive = background != null && sprite.toString().equals(background.get("sprite"));
            cell = adjacent ? previous.index + 1 : consecutive ? cell + 1 : 0;
            rows.put(sprite, new Row(adjacent ? previous.left : bounds.left(), bounds.right(), bounds.top(),
                    bounds.width(), bounds.height(), cell));
        }
        background = sprite == null ? null : entry;
    }

    void picture(String type, ScreenRectangle bounds) {
        fluid = null;
        stillSprite = null;
        if (truncated || bounds == null) {
            return;
        }
        Map<String, Object> entry = entry(bounds);
        if (entry == null) {
            return;
        }
        entry.put("kind", "gpu");
        entry.put("type", type);
    }

    private void material(Map<String, Object> entry, Identifier sprite, Identifier candidate) {
        String path = sprite.getPath();
        if (candidate != null) {
            entry.put("material", "fluid");
            entry.put("fluid", candidate.toString());
        } else if (path.startsWith("gas/") || path.contains("/gas/")) {
            entry.put("material", "gas");
        } else if (path.startsWith("chemical/") || path.startsWith("mek_chemical/")
                || path.equals("mek_liquid/liquid") || path.equals("mek_liquid/steam")) {
            entry.put("material", "chemical");
        }
        if (entry.containsKey("material")) {
            attachBackground(entry);
        }
    }

    void item(Identifier item, int count, int x, int y, Matrix3x2fc pose, ScreenRectangle scissor) {
        fluid = null;
        stillSprite = null;
        if (count <= 0) {
            return;
        }
        Map<String, Object> entry = transformed(new ScreenRectangle(x, y, 16, 16), pose, scissor);
        if (entry == null) {
            return;
        }
        entry.put("kind", "item");
        entry.put("item", item.toString());
        entry.put("count", count);
        attachBackground(entry);
    }

    private void attachBackground(Map<String, Object> entry) {
        if (background != null && contains(background, entry, "x", "width")
                && contains(background, entry, "y", "height")) {
            entry.put("background", background.get("sprite"));
            entry.put("cell", cell);
        }
    }

    private static boolean contains(Map<String, Object> outer, Map<String, Object> inner, String axis, String size) {
        int offset = (int) inner.get(axis) - (int) outer.get(axis);
        return offset >= 0 && offset + (int) inner.get(size) <= (int) outer.get(size);
    }

    void edit(String type, boolean focused, ScreenRectangle area, Matrix3x2fc pose, ScreenRectangle scissor) {
        Map<String, Object> entry = transformed(area, pose, scissor);
        if (entry == null) {
            return;
        }
        entry.put("kind", "edit");
        entry.put("type", type);
        entry.put("focused", focused);
    }

    private Map<String, Object> transformed(ScreenRectangle area, Matrix3x2fc pose, ScreenRectangle scissor) {
        if (truncated) {
            return null;
        }
        ScreenRectangle bounds = area.transformMaxBounds(pose);
        return entry(scissor == null ? bounds : scissor.intersection(bounds));
    }

    private Map<String, Object> entry(ScreenRectangle area) {
        if (area == null) {
            return null;
        }
        ScreenRectangle bounds = viewport.intersection(area);
        if (bounds == null) {
            return null;
        }
        if (entries.size() >= LIMIT) {
            truncated = true;
            return null;
        }
        LinkedHashMap<String, Object> entry = new LinkedHashMap<String, Object>();
        entry.put("source", "inferred");
        entry.put("path", "draw/" + entries.size());
        entry.put("x", bounds.left());
        entry.put("y", bounds.top());
        entry.put("width", bounds.width());
        entry.put("height", bounds.height());
        entries.add(entry);
        return entry;
    }

    private static void blit(Map<String, Object> entry, Identifier sprite, int color,
                             float u0, float u1, float v0, float v1) {
        entry.put("kind", "sprite");
        entry.put("color", color);
        if (sprite != null) {
            entry.put("sprite", sprite.toString());
        }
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
