package dev.mce2e.game.client.mixin.v1_12_2;

import net.minecraft.util.Timer;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Minecraft.class)
public interface MinecraftAccess {
    @Accessor("timer") Timer mce2e$timer();
    @Accessor("rightClickDelayTimer") int mce2e$rightClickDelayTimer();
    @Accessor("rightClickDelayTimer") void mce2e$rightClickDelayTimer(int ticks);
    @Invoker("resize") void mce2e$resize(int width, int height);
}
