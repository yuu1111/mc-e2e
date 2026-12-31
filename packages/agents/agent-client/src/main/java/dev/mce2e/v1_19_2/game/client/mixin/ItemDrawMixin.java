package dev.mce2e.v1_19_2.game.client.mixin;

import com.mojang.math.Matrix4f;
import dev.mce2e.game.client.DrawCapture;
import java.util.Map;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Registry;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemRenderer.class)
abstract class ItemDrawMixin {
    @Inject(method = "renderGuiItem(Lnet/minecraft/world/item/ItemStack;IILnet/minecraft/client/resources/model/BakedModel;)V",
            at = @At("HEAD"))
    private void mce2e$item(ItemStack stack, int x, int y, BakedModel model, CallbackInfo ci) {
        if (!DrawCapture.active() || stack.isEmpty()) {
            return;
        }
        Matrix4f pose = new Matrix4f();
        pose.setIdentity();
        Map<String, Object> entry = DrawCapture.add(pose, "item", x, y, 16, 16);
        if (entry != null) {
            entry.put("item", Registry.ITEM.getKey(stack.getItem()).toString());
            entry.put("count", stack.getCount());
        }
    }
}
