package dev.mce2e.v1_16_5.game.client;

class GameInputMethods {
    static void moveCursor(Minecraft mc, Screen screen, double x, double y) {
        Window window = WindowResize.window(mc);
        mc.mouseHandler.setIgnoreFirstMove();
        ((MouseAccess) mc.mouseHandler).mce2e$onMove(window.getWindow(), x * window.getScreenWidth() / window.getGuiScaledWidth(),
                y * window.getScreenHeight() / window.getGuiScaledHeight());
        screen.mouseMoved(x, y);
    }

    static boolean mouseClicked(Screen screen, MouseButtonEvent event) {
        return screen.mouseClicked(event.x(), event.y(), event.button());
    }
}
