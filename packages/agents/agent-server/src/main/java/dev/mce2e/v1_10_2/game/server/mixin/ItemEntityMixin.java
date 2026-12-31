package dev.mce2e.v1_10_2.game.server.mixin;

import dev.mce2e.game.server.ServerEventSink;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemEntity.class)
abstract class ItemEntityMixin {
    @Unique private ItemStack mce2e$original;

    @Inject(method = "playerTouch", at = @At("HEAD"))
    private void mce2e$before(Player player, CallbackInfo ci) {
        if (player instanceof ServerPlayer) {
            mce2e$original = ((ItemEntity) (Object) this).getItem().copy();
        }
    }

    @Inject(method = "playerTouch", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;take(Lnet/minecraft/world/entity/Entity;I)V"))
    private void mce2e$pickup(Player player, CallbackInfo ci) {
        if (!(player instanceof ServerPlayer)) {
            return;
        }
        ItemStack remaining = ((ItemEntity) (Object) this).getItem();
        int count = mce2e$original.stackSize - (remaining == null ? 0 : remaining.stackSize);
        if (count > 0) {
            ServerEventSink.pickup(player, mce2e$original.getItem(), count);
        }
    }
}
