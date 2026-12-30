package dev.mce2e.game.server.mixin.v1_19_2;

class CombatTrackerMixinMethods {
    @Inject(method = "recordDamage", at = @At("RETURN"))
    private void mce2e$damage(DamageSource source, float health, float amount, CallbackInfo ci) {
        if (mob.getCommandSenderWorld() instanceof ServerLevel) {
            ServerEventSink.damage(mob, source, amount);
        }
    }
}
