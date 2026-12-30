package dev.mce2e.server.mixin.v26_4_1;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.mce2e.server.event.BlockPlacement;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ItemStack.class)
abstract class ItemStackMixin {
    @WrapMethod(method = "useOn")
    private InteractionResult mce2e$use(UseOnContext context, Operation<InteractionResult> original) {
        return BlockPlacement.use(context, () -> original.call(context));
    }
}
