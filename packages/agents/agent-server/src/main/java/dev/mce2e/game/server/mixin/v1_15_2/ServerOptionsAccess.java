package dev.mce2e.game.server.mixin.v1_15_2;

import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(MinecraftServer.class)
public interface ServerOptionsAccess {
    @Accessor("levelHasStartingBonusChest")
    boolean mce2e$bonusChest();
}
