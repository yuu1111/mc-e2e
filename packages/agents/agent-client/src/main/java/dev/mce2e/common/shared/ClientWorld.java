package dev.mce2e.common.shared;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.core.BlockPos;

public final class ClientWorld {
    private ClientWorld() {}

    public static String dimension(Minecraft game) {
        return game.level == null ? null : game.level.dimension().location().toString();
    }

    public static boolean playerSectionReady(Minecraft game) {
        return game.player != null && SectionVisibility.INSTANCE.ready(game);
    }

    public static boolean sectionQueueEmpty(Minecraft game) {
        SectionRenderDispatcher dispatcher = game.levelRenderer.getSectionRenderDispatcher();
        return dispatcher == null || dispatcher.isQueueEmpty();
    }

    public static float settleVignette(Minecraft game) {
        LocalPlayer player = game.player;
        BlockPos eye = BlockPos.containing(player.getX(), player.getEyeY(), player.getZ());
        float light = LightTexture.getBrightness(game.level.dimensionType(), game.level.getMaxLocalRawBrightness(eye));
        float brightness = Math.max(0.0F, Math.min(1.0F - light, 1.0F));
        ClientHud.INSTANCE.setVignette(game, brightness);
        return brightness;
    }
}
