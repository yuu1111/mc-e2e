package dev.mce2e.v1_15_2.game.client.mixin;

class ClientLevelFreezeMixinMethods {
    @Inject(method = "animateTick", at = @At("HEAD"), cancellable = true)
    private void mce2e$freezeLevel(CallbackInfo ci);
}
