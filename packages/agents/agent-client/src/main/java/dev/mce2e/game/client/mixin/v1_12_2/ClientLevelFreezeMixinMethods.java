package dev.mce2e.game.client.mixin.v1_12_2;

class ClientLevelFreezeMixinMethods {
    @ModifyArg(method = "tick()V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/WorldClient;setTotalWorldTime(J)V"))
    private long mce2e$freezeEntity(long time);

    @ModifyArg(method = "tick()V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/WorldClient;setWorldTime(J)V"))
    private long mce2e$freezeBlockEntities(long time);

    @Inject(method = "doVoidFogParticles", at = @At("HEAD"), cancellable = true)
    private void mce2e$freezeLevel(CallbackInfo ci);
}
