package dev.mce2e.game.client.v1_13_2;

class MenuInferenceMethods {
    private static AbstractContainerMenu menu(AbstractContainerScreen screen) {
        return screen.inventorySlots;
    }

    private static String menuType(Screen screen) {
        return screen instanceof AbstractContainerScreen container
                ? ClientUiTree.typeName(menu(container).getClass()) : "";
    }
}
