package dev.mce2e.game.server.mixin.v1_21_1_game;

import dev.mce2e.game.server.ServerEventSink;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.CombatTracker;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CombatTracker.class)
abstract class CombatTrackerMixin {
    @Shadow @Final private LivingEntity mob;

    @Inject(method = "recordDamage", at = @At("RETURN"))
    private void mce2e$damage(DamageSource source, float amount, CallbackInfo ci) {
        if (mob.getCommandSenderWorld() instanceof ServerLevel) {
            ServerEventSink.damage(mob, source, amount);
        }
    }
}
