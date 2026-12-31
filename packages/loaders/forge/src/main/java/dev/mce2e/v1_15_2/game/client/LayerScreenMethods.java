package dev.mce2e.v1_15_2.game.client;

class LayerScreenMethods {
    static void render(Screen screen, int x, int y, float partialTick) {
        ClientHooks.drawScreen(screen, x, y, partialTick);
    }
}
