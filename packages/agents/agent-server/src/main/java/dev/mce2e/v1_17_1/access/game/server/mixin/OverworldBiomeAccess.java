package dev.mce2e.v1_17_1.access.game.server.mixin;

import net.minecraft.world.level.biome.OverworldBiomeSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(OverworldBiomeSource.class)
public interface OverworldBiomeAccess {
    @Accessor("largeBiomes")
    boolean mce2e$largeBiomes();
}
