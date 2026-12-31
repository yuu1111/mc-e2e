package dev.mce2e.game.client.v1_12_2;

import dev.mce2e.game.client.mixin.ScreenInputAccess;
import dev.mce2e.game.window.HiddenWindow;
import org.lwjgl.opengl.Display;
import org.lwjgl.input.Mouse;

class ClientBridgeMethods {
    private static String playerName(Minecraft minecraft) {
        return minecraft.player == null ? null : minecraft.player.getGameProfile().getName();
    }

    private static WindowState windowState(Minecraft minecraft) {
        return new WindowState(HiddenWindow.hidden(), Display.isActive(), Mouse.isGrabbed(), Mouse.isGrabbed());
    }

    private static void releaseCursor(Minecraft mc) {
        if (Mouse.isGrabbed()) {
            mc.mouseHelper.ungrabMouseCursor();
        }
    }

    private static int modifier(String name) {
        return LwjglInput.modifier(name);
    }

    private static boolean press(Minecraft minecraft, GuiEventListener element, double x, double y) {
        return LwjglInput.click(currentScreen(), (int) x, (int) y, 0);
    }

    private static void release(Screen screen, GuiEventListener element, double x, double y) {
        ((ScreenInputAccess) screen).mce2e$mouseReleased((int) x, (int) y, 0);
    }

    private static void focusChild(ContainerEventHandler container, GuiEventListener child) {
        for (EditBox box : TextFields.fields(container)) {
            box.setFocused(box == child);
        }
    }

    private static void focus(Screen screen, EditBox editBox) {
        focusChild(screen, editBox);
        editBox.setFocused(true);
    }

    static Path savesDirectory(Minecraft minecraft) {
        return minecraft.gameDir.toPath().resolve("saves");
    }

    private static void openWorld(Minecraft minecraft, TitleScreen title, String name) {
        minecraft.launchIntegratedServer(name, name, null);
    }
}
