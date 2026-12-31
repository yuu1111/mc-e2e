package dev.mce2e.v1_18_2.game.client;

class ClientBridgeMethods {
    private static boolean notificationsClear(Minecraft minecraft) {
        net.minecraft.client.gui.components.toasts.ToastComponent toasts = minecraft.getToasts();
        return ((ToastAccess) toasts).mce2e$queued().isEmpty() && VisibleToasts.empty(toasts);
    }

    private static void openWorld(Minecraft minecraft, TitleScreen title, String name) {
        minecraft.loadLevel(name);
    }
}
