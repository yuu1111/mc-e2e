package dev.mce2e.v1_10_2.game.client.mixin;

class ParticleFreezeMixinMethods {
    @Inject(method = {"updateEffects", "addEffect",
            "emitParticleAtEntity(Lnet/minecraft/entity/Entity;Lnet/minecraft/util/EnumParticleTypes;)V"},
            at = @At("HEAD"), cancellable = true, require = 3)
    private void mce2e$freezeParticles(CallbackInfo ci);
}
