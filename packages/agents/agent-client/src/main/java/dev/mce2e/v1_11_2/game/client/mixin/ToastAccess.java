package dev.mce2e.v1_11_2.game.client.mixin;

import net.minecraft.client.gui.achievement.GuiAchievement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(GuiAchievement.class)
public interface ToastAccess {
    @Accessor("notificationTime") long mce2e$notificationTime();
}
