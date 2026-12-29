package dev.mce2e.shared;

class ClientWorld {
    public static float settleVignette(Minecraft game) {
        LocalPlayer player = game.player;
        BlockPos eye = new BlockPos(player.getX(), player.getEyeY(), player.getZ());
        float light = Lightmap.getBrightness(game.level.dimensionType(), game.level.getMaxLocalRawBrightness(eye));
        float brightness = Math.max(0.0F, Math.min(1.0F - light, 1.0F));
        ClientHud.INSTANCE.setVignette(game, brightness);
        return brightness;
    }
}
