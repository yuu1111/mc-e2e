package dev.mce2e.v1_21_1.access.game.server.mixin;

import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.storage.PrimaryLevelData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(PrimaryLevelData.class)
public interface WorldSettingsAccess {
    @Accessor("settings")
    void mce2e$settings(LevelSettings settings);
}
