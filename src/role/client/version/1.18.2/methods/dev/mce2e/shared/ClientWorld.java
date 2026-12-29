package dev.mce2e.shared;

class ClientWorld {
    private static float eyeLight(Minecraft game) {
        return game.player.getBrightness();
    }
}
