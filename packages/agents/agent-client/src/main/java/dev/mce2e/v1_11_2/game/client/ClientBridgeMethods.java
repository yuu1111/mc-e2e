package dev.mce2e.v1_11_2.game.client;

class ClientBridgeMethods {
    static Path savesDirectory(Minecraft minecraft) {
        return minecraft.mcDataDir.toPath().resolve("saves");
    }

    private static boolean titleSettled(TitleAccess title) {
        return title.mce2e$backgroundTexture() != null;
    }

    private static boolean notificationsClear(Minecraft minecraft) {
        return ((ToastAccess) minecraft.guiAchievement).mce2e$notificationTime() == 0L;
    }
}
