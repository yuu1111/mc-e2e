package dev.mce2e.v1_16_5.game.client;

class MenuInferenceMethods {
    private static boolean playerSlot(Slot slot, LocalPlayer player) {
        return slot.container == player.inventory;
    }

    private static boolean click(Screen screen, double x, double y) {
        return screen.mouseClicked(x, y, 0);
    }
}
