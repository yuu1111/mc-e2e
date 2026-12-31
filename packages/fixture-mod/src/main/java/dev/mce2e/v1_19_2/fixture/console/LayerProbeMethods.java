package dev.mce2e.v1_19_2.fixture.console;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.GuiComponent;

class LayerProbeMethods {
    public static void event(PoseStack gui) {
        GuiComponent.fill(gui, 10, 10, 26, 26, 0xffff00ff);
        eventPhase = !eventPhase;
        GuiComponent.fill(gui, 100, 10, 116, 26, eventPhase ? 0xffff0000 : 0xff00ff00);
    }

    static void direct(PoseStack gui) {
        drawTargets();
    }
}
