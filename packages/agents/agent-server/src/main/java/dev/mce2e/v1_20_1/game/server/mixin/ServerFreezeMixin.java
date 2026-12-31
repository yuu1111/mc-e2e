package dev.mce2e.v1_20_1.game.server.mixin;

import dev.mce2e.game.server.TickFreeze;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftServer.class)
abstract class ServerFreezeMixin implements TickFreeze.Access {
    @Unique private final TickFreeze mce2e$freeze = new TickFreeze();

    @Override
    public TickFreeze mce2e$freeze() {
        return mce2e$freeze;
    }

    @Inject(method = "tickChildren", at = @At("HEAD"))
    private void mce2e$beginTick(CallbackInfo ci) {
        mce2e$freeze.beginTick((MinecraftServer) (Object) this);
    }
}
