package dev.mce2e.testmod;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

final class LayerProbe {
    static final Identifier ID = Identifier.fromNamespaceAndPath(TestMod.ID, "layer_probe");

    private LayerProbe() {}

    static boolean enabled() {
        return "1".equals(System.getenv("MCE2E_TEST_LAYER_PROBE"));
    }

    static void draw(GuiGraphicsExtractor graphics) {
        int x = graphics.guiWidth() / 4;
        int y = graphics.guiHeight() / 4;
        graphics.enableScissor(x - 16, y - 8, x + 16, y + 8);
        try {
            graphics.fill(x - 32, y - 16, x, y + 16, 0xffff00ff);
            graphics.fill(x, y - 16, x + 32, y + 16, 0x8000ffff);
        } finally {
            graphics.disableScissor();
        }
    }
}
