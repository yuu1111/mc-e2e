package dev.mce2e.bridge120.server.mixin;

import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.storage.PrimaryLevelData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(PrimaryLevelData.class)
public interface WorldSettingsAccess {
    @Accessor("settings")
    void mce2e$settings(LevelSettings settings);
}
