package dev.mce2e.v1_14_4.game.server.mixin;

class BlockItemMixinMethods {
    @org.spongepowered.asm.mixin.Unique
    private static boolean mce2e$placedBlock(InteractionResult result) {
        return result == InteractionResult.SUCCESS;
    }
}
