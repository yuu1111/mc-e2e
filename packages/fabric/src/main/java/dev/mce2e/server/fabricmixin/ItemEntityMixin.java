package dev.mce2e.server.fabricmixin;

import dev.mce2e.server.ServerEventSink;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.LocalCapture;

@Mixin(ItemEntity.class)
abstract class ItemEntityMixin {
    // At return, vanilla has restored the original count on discarded stacks.
    @Inject(method = "playerTouch", locals = LocalCapture.CAPTURE_FAILHARD, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;take(Lnet/minecraft/world/entity/Entity;I)V"))
    private void mce2e$pickup(Player player, CallbackInfo ci, ItemStack stack, Item item, int originalCount) {
        ServerEventSink.pickup(player, item, originalCount - stack.getCount());
    }
}
