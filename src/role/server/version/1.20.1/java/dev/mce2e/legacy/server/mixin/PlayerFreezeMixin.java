package dev.mce2e.legacy.server.mixin;

import dev.mce2e.legacy.server.TickFreeze;
import net.minecraft.network.Connection;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerList.class)
abstract class PlayerFreezeMixin {
    @Inject(method = "placeNewPlayer", at = @At("RETURN"))
    private void mce2e$syncFreeze(Connection connection, ServerPlayer player, CallbackInfo ci) {
        TickFreeze.of(player.serverLevel().getServer()).sync(player, false);
    }
}
