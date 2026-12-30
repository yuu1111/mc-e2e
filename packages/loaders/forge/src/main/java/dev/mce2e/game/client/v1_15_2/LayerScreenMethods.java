package dev.mce2e.game.client.v1_15_2;

class LayerScreenMethods {
    static void render(Screen screen, int x, int y, float partialTick) {
        ClientHooks.drawScreen(screen, x, y, partialTick);
    }
}
