package dev.mce2e.game.client.mixin.v1_15_2;

class ClientLevelFreezeMixinMethods {
    @Inject(method = "animateTick", at = @At("HEAD"), cancellable = true)
    private void mce2e$freezeLevel(CallbackInfo ci);
}
