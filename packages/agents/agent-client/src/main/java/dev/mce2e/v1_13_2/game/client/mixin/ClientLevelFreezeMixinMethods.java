package dev.mce2e.v1_13_2.game.client.mixin;

import org.spongepowered.asm.mixin.injection.ModifyArg;

class ClientLevelFreezeMixinMethods {
    @ModifyArg(method = "tick(Ljava/util/function/BooleanSupplier;)V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/WorldClient;setTotalWorldTime(J)V"))
    private long mce2e$freezeEntity(long time) {
        return mce2e$paused ? time - 1 : time;
    }

    @ModifyArg(method = "tick(Ljava/util/function/BooleanSupplier;)V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/WorldClient;setDayTime(J)V"))
    private long mce2e$freezeBlockEntities(long time) {
        return mce2e$paused ? time - 1 : time;
    }

    @Inject(method = "animateTick(III)V", at = @At("HEAD"), cancellable = true)
    private void mce2e$freezeLevel(CallbackInfo ci);
}
