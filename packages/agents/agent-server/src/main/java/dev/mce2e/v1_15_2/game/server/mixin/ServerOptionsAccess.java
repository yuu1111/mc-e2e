package dev.mce2e.v1_15_2.game.server.mixin;

import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(MinecraftServer.class)
public interface ServerOptionsAccess {
    @Accessor("levelHasStartingBonusChest")
    boolean mce2e$bonusChest();
}
