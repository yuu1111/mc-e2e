package dev.mce2e.v1_13_2.game.client;

class ClientBridgeMethods {
    static Path savesDirectory(Minecraft minecraft) {
        return minecraft.getSaveLoader().getWorldFolder("");
    }

    private static int loadedChunks(Minecraft minecraft) {
        return minecraft.level == null ? 0
                : ((ClientPacketAccess) minecraft.level.getChunkSource()).mce2e$loadedChunks().size();
    }

    private static int renderDistance(Minecraft minecraft) {
        return minecraft.options.renderDistance;
    }

    private static int expectedChunks(int renderDistance) {
        int diameter = 2 * Mth.clamp(renderDistance, 3, 32) + 1;
        return diameter * diameter;
    }

    private static String overlayName(Minecraft minecraft) {
        Screen screen = minecraft.screen;
        return screen != null && ClientUiTree.loadingScreen(screen.getClass()) ? ClientUiTree.screenName(screen) : null;
    }

    private static boolean titleSettled(TitleAccess title) {
        return title.mce2e$copyrightWidth() > 0;
    }

    private static void focusChild(ContainerEventHandler container, GuiEventListener child) {
        container.focusOn(child);
    }

    private static void focus(Screen screen, EditBox editBox) {
        screen.focusOn(editBox);
        editBox.setFocus(true);
    }

    private static TitleScreen idleTitle(Minecraft minecraft) {
        if (!(minecraft.screen instanceof TitleScreen title) || minecraft.level != null
                || minecraft.getSingleplayerServer() != null) {
            throw BridgeException.conflict("WORLD_NOT_IDLE", "World loading requires an idle title screen");
        }
        return title;
    }
}
