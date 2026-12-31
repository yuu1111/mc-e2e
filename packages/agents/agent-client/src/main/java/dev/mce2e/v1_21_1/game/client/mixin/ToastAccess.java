package dev.mce2e.v1_21_1.game.client.mixin;

import net.minecraft.client.gui.components.toasts.ToastComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ToastComponent.class)
public interface ToastAccess {
    @Accessor("visible") java.util.List<?> mce2e$visible();
    @Accessor("queued") java.util.Deque<?> mce2e$queued();
}
