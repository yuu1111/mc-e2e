package dev.mce2e.game.server.mixin.v1_15_2;

class DeathMixinMethods {
    @Inject(method = "die", at = @At("RETURN"))
    private void mce2e$death(DamageSource source, CallbackInfo ci) {
        LivingEntity entity = (LivingEntity) (Object) this;
        if (entity.getCommandSenderWorld() instanceof ServerLevel && entity.getHealth() <= 0.0F) {
            ServerEventSink.death(entity, source);
        }
    }
}
