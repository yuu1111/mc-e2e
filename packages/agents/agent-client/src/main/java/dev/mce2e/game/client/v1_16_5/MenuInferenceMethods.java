package dev.mce2e.game.client.v1_16_5;

class MenuInferenceMethods {
    private static boolean playerSlot(Slot slot, LocalPlayer player) {
        return slot.container == player.inventory;
    }

    private static boolean click(Screen screen, double x, double y) {
        return screen.mouseClicked(x, y, 0);
    }
}
