package dev.mce2e.game.client.mixin.v1_16_5;

class ClientLevelFreezeMixinMethods {
    @Inject(method = "tickNonPassenger", at = @At("HEAD"), cancellable = true)
    private void mce2e$freezeEntity(Entity entity, CallbackInfo ci) {
        if (!mce2e$paused || entity instanceof Player || entity.isVehicle()
                && entity.getSelfAndPassengers().anyMatch(Player.class::isInstance)) {
            return;
        }
        entity.xOld = entity.xo = entity.getX();
        entity.yOld = entity.yo = entity.getY();
        entity.zOld = entity.zo = entity.getZ();
        entity.yRotO = entity.yRot;
        entity.xRotO = entity.xRot;
        ci.cancel();
    }
}
