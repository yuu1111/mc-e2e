package dev.mce2e.v1_11_2.shared;

class ClientWorldMethods {
    private static float eyeLight(Minecraft game) {
        return game.player.getBrightness(1.0F);
    }
}
