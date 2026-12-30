package dev.mce2e.game.client.mixin.v1_20_1;

import dev.mce2e.game.client.FrozenLevel;
import dev.mce2e.game.server.TickFreeze;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientLevel.class)
abstract class ClientLevelFreezeMixin implements FrozenLevel {
    @Shadow @Final private ClientPacketListener connection;
    @Unique private TickFreeze.ClientTick mce2e$previous;
    @Unique private boolean mce2e$paused;
    @Unique private int mce2e$weatherTicks;

    @Override
    public int mce2e$weatherTicks() {
        return mce2e$weatherTicks;
    }

    @Override
    public boolean mce2e$paused() {
        return mce2e$paused;
    }

    @Override
    public void mce2e$beginTick() {
        MinecraftServer server = Minecraft.getInstance().getSingleplayerServer();
        if (server == null) {
            mce2e$paused = ((TickFreeze.Remote) connection).mce2e$pauseClientTick();
        } else {
            TickFreeze.ClientTick tick = TickFreeze.of(server).clientTick();
            mce2e$paused = tick.frozen()
                    && (mce2e$previous == null || mce2e$previous.steps() == tick.steps());
            mce2e$previous = tick;
        }
        if (!mce2e$paused) {
            mce2e$weatherTicks++;
        }
    }

    @Inject(method = "tickNonPassenger", at = @At("HEAD"), cancellable = true)
    private void mce2e$freezeEntity(Entity entity, CallbackInfo ci) {
        if (!mce2e$paused || entity instanceof Player || entity.isVehicle()
                && entity.getSelfAndPassengers().anyMatch(Player.class::isInstance)) {
            return;
        }
        entity.setOldPosAndRot();
        ci.cancel();
    }

    @Inject(method = "tickEntities", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientLevel;tickBlockEntities()V"), cancellable = true)
    private void mce2e$freezeBlockEntities(CallbackInfo ci) {
        if (mce2e$paused) {
            ci.cancel();
        }
    }

    @Inject(method = {"tickTime", "animateTick"}, at = @At("HEAD"), cancellable = true)
    private void mce2e$freezeLevel(CallbackInfo ci) {
        if (mce2e$paused) {
            ci.cancel();
        }
    }
}
