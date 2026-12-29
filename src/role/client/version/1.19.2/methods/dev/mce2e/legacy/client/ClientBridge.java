package dev.mce2e.legacy.client;

class ClientBridge {
    private static boolean press(Minecraft minecraft, GuiEventListener element, double x, double y) {
        return element.mouseClicked(x, y, 0);
    }

    private static void focus(Screen screen, EditBox editBox) {
        if (screen.getFocused() instanceof EditBox previous && previous != editBox) {
            previous.setFocus(false);
        }
        screen.setFocused(editBox);
        editBox.setFocus(true);
    }
}
