package dev.mce2e.game.window.v1_21_1_game;

public final class HiddenWindow {
    private HiddenWindow() {}

    public static boolean requested() {
        String value = System.getenv("MCE2E_HEADLESS");
        if (value == null) {
            value = System.getProperty("mce2e.headless", "false");
        }
        return value.equals("1") || value.equalsIgnoreCase("true") || value.equalsIgnoreCase("yes");
    }
}
