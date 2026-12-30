package dev.mce2e.shared.v1_19_2;

class ClientWorldMethods {
    private static float eyeLight(Minecraft game) {
        LocalPlayer player = game.player;
        BlockPos eye = new BlockPos(player.getX(), player.getEyeY(), player.getZ());
        return LightTexture.getBrightness(game.level.dimensionType(), game.level.getMaxLocalRawBrightness(eye));
    }

    public static float settleVignette(Minecraft game) {
        float light = eyeLight(game);
        float brightness = Math.max(0.0F, Math.min(1.0F - light, 1.0F));
        ClientHud.INSTANCE.setVignette(game, brightness);
        return brightness;
    }
}
