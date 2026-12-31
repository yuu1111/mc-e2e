package dev.mce2e.v1_21_1.fixture.console;

import dev.mce2e.protocol.SemanticUi;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class ConsoleScreen extends Screen {
    private final Power power = new Power();

    private ConsoleScreen() {
        super(Component.nullToEmpty("Console"));
    }

    static void open() {
        Minecraft.getInstance().setScreen(new ConsoleScreen());
    }

    @Override
    protected void init() {
        Button button = Button.builder(power.label(), power::toggle)
                .bounds(width / 2 - 60, height / 2, 120, 20).build();
        SemanticUi.describe(button, power::info);
        addRenderableWidget(button);
        addRenderableWidget(Button.builder(Component.nullToEmpty("Meter"), ignored -> Minecraft.getInstance().setScreen(new MeterScreen()))
                .bounds(width / 2 - 60, height / 2 + 23, 120, 20).build());
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int x = width / 2;
        int y = height / 2;
        graphics.fill(0, 0, width, height, 0xff101821);
        graphics.fill(x - 80, y - 40, x + 80, y + 40, 0xff243245);
        graphics.fill(x - 80, y - 40, x + 80, y - 37, power.enabled ? 0xff50ef98 : 0xffec8064);
        graphics.drawCenteredString(font, title, x, y - 21, 0xffffffff);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private static final class Power {
        private boolean enabled;

        Component label() {
            return Component.nullToEmpty(enabled ? "Power: ON" : "Power: OFF");
        }

        void toggle(Button button) {
            enabled = !enabled;
            button.setMessage(label());
        }

        SemanticUi.Info info() {
            return new SemanticUi.Info("power", "switch", "Power", Map.of("checked", enabled),
                    enabled ? "on" : "off", true);
        }
    }
}
