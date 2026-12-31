package dev.mce2e.game.server.mixin.v1_20_1_functions;

import dev.mce2e.game.server.TickFreeze;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.ServerFunctionManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerFunctionManager.class)
abstract class ServerFunctionMixin {
    @Shadow @Final MinecraftServer server;

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void mce2e$freeze(CallbackInfo ci) {
        if (TickFreeze.of(server).paused()) {
            ci.cancel();
        }
    }
}
