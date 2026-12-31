package dev.mce2e.game.client.mixin.v1_12_2;

class ParticleFreezeMixinMethods {
    @Inject(method = {"updateEffects", "addEffect",
            "emitParticleAtEntity(Lnet/minecraft/entity/Entity;Lnet/minecraft/util/EnumParticleTypes;)V",
            "emitParticleAtEntity(Lnet/minecraft/entity/Entity;Lnet/minecraft/util/EnumParticleTypes;I)V"},
            at = @At("HEAD"), cancellable = true, require = 4)
    private void mce2e$freezeParticles(CallbackInfo ci);
}
