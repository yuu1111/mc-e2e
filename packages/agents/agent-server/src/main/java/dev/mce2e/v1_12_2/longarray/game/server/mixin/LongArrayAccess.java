package dev.mce2e.v1_12_2.longarray.game.server.mixin;

import net.minecraft.nbt.NBTTagLongArray;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(NBTTagLongArray.class)
public interface LongArrayAccess {
    @Accessor("data")
    long[] mce2e$values();
}
