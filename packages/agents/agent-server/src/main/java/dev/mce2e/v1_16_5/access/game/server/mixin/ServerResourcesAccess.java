package dev.mce2e.v1_16_5.access.game.server.mixin;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.ServerResources;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(MinecraftServer.class)
public interface ServerResourcesAccess {
    @Accessor("resources")
    ServerResources mce2e$resources();
}
