package dev.mce2e.bridge121.client.mixin;

import dev.mce2e.bridge121.client.DrawCapture;
import java.util.Map;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GuiGraphics.class)
abstract class GuiDrawMixin {
    @Unique
    private Matrix4f mce2e$pose() {
        return ((GuiGraphics) (Object) this).pose().last().pose();
    }

    @Inject(method = "drawString(Lnet/minecraft/client/gui/Font;Ljava/lang/String;IIIZ)I", at = @At("HEAD"))
    private void mce2e$string(Font font, String text, int x, int y, int color, boolean shadow, CallbackInfoReturnable<Integer> ci) {
        if (DrawCapture.active() && text != null) {
            DrawCapture.text(mce2e$pose(), "text", text, x, y, font.width(text), font.lineHeight);
        }
    }

    @Inject(method = "drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;IIIZ)I", at = @At("HEAD"))
    private void mce2e$text(Font font, FormattedCharSequence text, int x, int y, int color, boolean shadow,
                            CallbackInfoReturnable<Integer> ci) {
        if (DrawCapture.active() && text != null) {
            DrawCapture.text(mce2e$pose(), "text", DrawCapture.string(text), x, y, font.width(text), font.lineHeight);
        }
    }

    @Inject(method = "fill(Lnet/minecraft/client/renderer/RenderType;IIIIII)V", at = @At("HEAD"))
    private void mce2e$fill(RenderType type, int x, int y, int endX, int endY, int z, int color, CallbackInfo ci) {
        if (!DrawCapture.active()) {
            return;
        }
        Map<String, Object> entry = DrawCapture.add(mce2e$pose(), "rect", x, y, endX - x, endY - y);
        if (entry != null) {
            entry.put("color", color);
        }
    }

    @Inject(method = "blitSprite(Lnet/minecraft/resources/ResourceLocation;IIIII)V", at = @At("HEAD"))
    private void mce2e$sprite(ResourceLocation id, int x, int y, int z, int w, int h, CallbackInfo ci) {
        if (!DrawCapture.active()) {
            return;
        }
        Map<String, Object> entry = DrawCapture.add(mce2e$pose(), "sprite", x, y, w, h);
        if (entry != null) {
            entry.put("sprite", id.toString());
        }
    }

    @Inject(method = "innerBlit(Lnet/minecraft/resources/ResourceLocation;IIIIIFFFF)V", at = @At("HEAD"))
    private void mce2e$texture(ResourceLocation id, int x, int endX, int y, int endY, int z,
                               float u0, float u1, float v0, float v1, CallbackInfo ci) {
        if (!DrawCapture.active() || id.getPath().equals("textures/atlas/gui.png")) {
            return;
        }
        Map<String, Object> entry = DrawCapture.add(mce2e$pose(), "sprite", x, y, endX - x, endY - y);
        if (entry != null) {
            entry.put("sprite", id.toString());
        }
    }

    @Inject(method = "renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/level/Level;"
            + "Lnet/minecraft/world/item/ItemStack;IIII)V", at = @At("HEAD"))
    private void mce2e$item(LivingEntity entity, Level level, ItemStack stack, int x, int y, int seed, int z, CallbackInfo ci) {
        if (!DrawCapture.active() || stack.isEmpty()) {
            return;
        }
        Map<String, Object> entry = DrawCapture.add(mce2e$pose(), "item", x, y, 16, 16);
        if (entry != null) {
            entry.put("item", BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
            entry.put("count", stack.getCount());
        }
    }
}
