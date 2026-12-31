package dev.mce2e.v1_21_1.entrypoint.game.server.mixin;

import net.minecraft.gametest.framework.GameTestTicker;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftServer.class)
abstract class ServerTickMixin {
    @Unique private boolean mce2e$advanced;

    @Inject(method = "tickServer", at = @At("HEAD"))
    private void mce2e$reset(CallbackInfo ci) {
        mce2e$advanced = false;
    }

    @Inject(method = "tickChildren", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/gametest/framework/GameTestTicker;tick()V"))
    private void mce2e$vanillaTick(CallbackInfo ci) {
        mce2e$advanced = true;
    }

    @Inject(method = "tickServer", at = @At("RETURN"))
    private void mce2e$advanceTests(CallbackInfo ci) {
        if (!mce2e$advanced && ((MinecraftServer) (Object) this).tickRateManager().runsNormally()) {
            GameTestTicker.SINGLETON.tick();
        }
    }
}
