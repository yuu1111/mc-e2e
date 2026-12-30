package dev.mce2e.game.client.mixin.v1_21_1_game;

import net.minecraft.client.gui.components.toasts.ToastComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ToastComponent.class)
public interface ToastAccess {
    @Accessor("visible") java.util.List<?> mce2e$visible();
    @Accessor("queued") java.util.Deque<?> mce2e$queued();
}
