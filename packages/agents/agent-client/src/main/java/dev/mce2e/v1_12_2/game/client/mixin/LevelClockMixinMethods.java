package dev.mce2e.v1_12_2.game.client.mixin;

class LevelClockMixinMethods {
    @Inject(method = "updateEntity(Lnet/minecraft/entity/Entity;)V", at = @At("HEAD"), cancellable = true)
    private void mce2e$freezeEntity(Entity entity, CallbackInfo ci);

    @Redirect(method = "updateEntities", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/ITickable;update()V"))
    private void mce2e$tickTileEntity(ITickable tile) {
        if (!(this instanceof FrozenLevel level) || !level.mce2e$paused()) {
            tile.update();
        }
    }
}
