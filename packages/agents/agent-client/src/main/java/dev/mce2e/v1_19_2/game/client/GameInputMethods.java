package dev.mce2e.v1_19_2.game.client;

class GameInputMethods {
    static void moveCursor(Minecraft mc, Screen screen, double x, double y) {
        Window window = mc.getWindow();
        mc.mouseHandler.setIgnoreFirstMove();
        ((MouseAccess) mc.mouseHandler).mce2e$onMove(window.getWindow(), x * window.getScreenWidth() / window.getGuiScaledWidth(),
                y * window.getScreenHeight() / window.getGuiScaledHeight());
        screen.mouseMoved(x, y);
        screen.afterMouseMove();
    }
}
