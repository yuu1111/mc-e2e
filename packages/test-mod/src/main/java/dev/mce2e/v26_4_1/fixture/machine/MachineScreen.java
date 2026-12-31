package dev.mce2e.v26_4_1.fixture.machine;

import dev.mce2e.protocol.SemanticUi;
import dev.mce2e.protocol.SemanticUi.Info;
import dev.mce2e.protocol.SemanticUi.Region;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

final class MachineScreen extends Screen {
    private final BlockPos pos;
    private Region pressed;

    private MachineScreen(BlockPos pos) {
        super(Component.literal("Machine"));
        this.pos = pos.immutable();
    }

    static void open(BlockPos pos) {
        Minecraft.getInstance().gui.setScreen(new MachineScreen(pos));
    }

    @Override
    protected void init() {
        pressed = null;
        SemanticUi.virtual(this, this::regions);
    }

    @Override
    public void removed() {
        SemanticUi.remove(this);
        super.removed();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private MachineEntity machine() {
        ClientLevel level = Minecraft.getInstance().level;
        return level != null && level.getBlockEntity(pos) instanceof MachineEntity entity ? entity : null;
    }

    private List<Region> regions() {
        MachineEntity m = machine();
        if (m == null) {
            return List.of();
        }
        int x = width / 2 - 100;
        int y = height / 2 - 56;
        return List.of(
                new Region(new Info("gauge", "gauge", "Energy", m.inspectState(), Integer.toString(m.energy()), false),
                        x, y, 200, 30, null),
                new Region(new Info("slot", "slot", "Diamond", Map.of("count", m.count()), Integer.toString(m.count()), true),
                        x, y + 36, 96, 22, (action, amount, target) -> switch (action) {
                            case "click" -> send("slot", 1);
                            case "drag" -> "player".equals(target) ? send("drag", 1) : "invalid_target";
                            default -> "unsupported_action";
                        }),
                new Region(new Info("player", "dropzone", "Player", Map.of(), "", false),
                        x + 104, y + 36, 96, 22, null),
                new Region(new Info("slider", "slider", "Level", Map.of("min", 0, "max", 10), Integer.toString(m.level()), true),
                        x, y + 64, 200, 22, (action, amount, target) -> {
                            if (!action.equals("set")) {
                                return "unsupported_action";
                            }
                            if (amount < 0 || amount > 10) {
                                return "out_of_range";
                            }
                            return send("slider", amount);
                        }),
                new Region(new Info("list", "list", "Page", Map.of("page", m.page()), Integer.toString(m.page()), true),
                        x, y + 92, 96, 22, (action, amount, target) -> {
                            if (!action.equals("scroll")) {
                                return "unsupported_action";
                            }
                            MachineEntity current = machine();
                            if (current == null) {
                                return "unavailable";
                            }
                            long page = (long) current.page() + amount;
                            if (page < 0 || page > 3) {
                                return "out_of_range";
                            }
                            return send("scroll", (int) page);
                        }),
                new Region(new Info("power", "button", "Power", Map.of(),
                        m.phase() == 0 ? "idle" : m.phase() < 10 ? "running" : "done", true),
                        x + 104, y + 92, 96, 22, (action, amount, target) ->
                                action.equals("click") ? send("power", 1) : "unsupported_action"));
    }

    private String send(String op, int value) {
        if (machine() == null) {
            return "unavailable";
        }
        MachineProtocol.send(pos, op, value);
        return null;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g) {
        int cx = width / 2;
        int cy = height / 2;
        g.fill(0, 0, width, height, 0xff101821);
        g.fill(cx - 110, cy - 84, cx + 110, cy + 68, 0xff243245);
        g.centeredText(font, title, cx, cy - 75, 0xffffffff);
        MachineEntity m = machine();
        if (m == null) {
            g.centeredText(font, "Unavailable", cx, cy, 0xffec8064);
            return;
        }
        for (Region r : regions()) {
            int x = r.x();
            int y = r.y();
            int w = r.width();
            int h = r.height();
            g.fill(x, y, x + w, y + h, 0xff142131);
            String label = r.info().name() + " " + r.info().value();
            switch (r.info().id()) {
                case "gauge" -> {
                    g.fill(x, y, x + w * m.energy() / 100, y + 5, 0xff50ef98);
                    g.fill(x, y + h - 5, x + w * m.phase() / 10, y + h, 0xffffb754);
                    label += "   Phase " + m.phase() + "/10";
                }
                case "slider" -> {
                    int thumb = x + (w - 6) * m.level() / 10;
                    g.fill(x, y + h - 4, thumb, y + h, 0xff408aab);
                    g.fill(thumb, y + h - 6, thumb + 6, y + h, 0xff70deff);
                }
                case "list" -> label = "Page " + m.page() + " / 3";
                case "player" -> label = "To player";
            }
            g.centeredText(font, label, x + w / 2, y + h / 2 - 4, 0xffffffff);
        }
    }

    private Region hit(double x, double y) {
        for (Region r : regions()) {
            if (x >= r.x() && x < r.x() + r.width() && y >= r.y() && y < r.y() + r.height()) {
                return r;
            }
        }
        return null;
    }

    private boolean slide(Region r, double x) {
        int value = (int) Math.round(10 * Math.clamp((x - r.x() - 3) / (r.width() - 6), 0.0, 1.0));
        return r.handler().apply("set", value, null) == null;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (!event.isLeftMouse()) {
            return false;
        }
        Region r = hit(event.x(), event.y());
        if (r == null || !r.info().actionable()) {
            return false;
        }
        switch (r.info().id()) {
            case "slider", "slot" -> {
                pressed = r;
                return r.info().id().equals("slot") || slide(r, event.x());
            }
            default -> { return r.handler().apply("click", 0, null) == null; }
        }
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (!event.isLeftMouse() || pressed == null) {
            return false;
        }
        return pressed.info().id().equals("slot") || slide(pressed, event.x());
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (!event.isLeftMouse() || pressed == null) {
            return false;
        }
        Region source = pressed;
        pressed = null;
        if (source.info().id().equals("slider")) {
            return true;
        }
        Region target = hit(event.x(), event.y());
        if (target == null) {
            return false;
        }
        String id = target.info().id();
        return source.handler().apply(id.equals("slot") ? "click" : "drag", 0, id) == null;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        Region r = hit(x, y);
        return vertical != 0 && r != null && r.info().id().equals("list")
                && r.handler().apply("scroll", vertical < 0 ? 1 : -1, null) == null;
    }
}
