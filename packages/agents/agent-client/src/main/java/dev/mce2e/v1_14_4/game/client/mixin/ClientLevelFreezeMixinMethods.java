package dev.mce2e.v1_14_4.game.client.mixin;

class ClientLevelFreezeMixinMethods {
    @Inject(method = "tickNonPassenger", at = @At("HEAD"), cancellable = true)
    private void mce2e$freezeEntity(Entity entity, CallbackInfo ci) {
        if (!mce2e$paused || entity instanceof Player || entity.isVehicle()
                && entity.getIndirectPassengers().stream().anyMatch(Player.class::isInstance)) {
            return;
        }
        entity.xOld = entity.xo = entity.x;
        entity.yOld = entity.yo = entity.y;
        entity.zOld = entity.zo = entity.z;
        entity.yRotO = entity.yRot;
        entity.xRotO = entity.xRot;
        ci.cancel();
    }
}
