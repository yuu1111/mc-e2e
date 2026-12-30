package dev.mce2e.game.client.v1_19_2;

import com.mojang.blaze3d.vertex.PoseStack;

class LayerScreenMethods {
    static void render(Screen screen, PoseStack gui, int x, int y, float partialTick) {
        ScreenEvents.beforeRender(screen).invoker().beforeRender(screen, gui, x, y, partialTick);
        screen.render(gui, x, y, partialTick);
        ScreenEvents.afterRender(screen).invoker().afterRender(screen, gui, x, y, partialTick);
    }
}
