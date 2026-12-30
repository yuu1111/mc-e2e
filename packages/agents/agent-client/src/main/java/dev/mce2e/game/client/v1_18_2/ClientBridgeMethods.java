package dev.mce2e.game.client.v1_18_2;

import net.minecraft.client.gui.components.toasts.ToastComponent;

class ClientBridgeMethods {
    private static boolean notificationsClear(Minecraft minecraft) {
        ToastComponent toasts = minecraft.getToasts();
        return ((ToastAccess) toasts).mce2e$queued().isEmpty() && VisibleToasts.empty(toasts);
    }

    private static void openWorld(Minecraft minecraft, TitleScreen title, String name) {
        minecraft.loadLevel(name);
    }
}
