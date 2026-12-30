package dev.mce2e.game.client.mixin.v1_20_1;

import dev.mce2e.game.client.FrozenLevel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ParticleEngine.class)
abstract class ParticleFreezeMixin {
    @Shadow protected ClientLevel level;

    @Inject(method = {"tick", "add",
            "createTrackingEmitter(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/core/particles/ParticleOptions;)V",
            "createTrackingEmitter(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/core/particles/ParticleOptions;I)V"},
            at = @At("HEAD"), cancellable = true, require = 4)
    private void mce2e$freezeParticles(CallbackInfo ci) {
        if (level instanceof FrozenLevel frozen && frozen.mce2e$paused()) {
            ci.cancel();
        }
    }
}
