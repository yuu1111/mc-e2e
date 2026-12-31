package dev.mce2e.v1_19_2.game.server.mixin;

class CombatTrackerMixinMethods {
    @Inject(method = "recordDamage", at = @At("RETURN"))
    private void mce2e$damage(DamageSource source, float health, float amount, CallbackInfo ci) {
        if (mob.getCommandSenderWorld() instanceof ServerLevel) {
            ServerEventSink.damage(mob, source, amount);
        }
    }
}
