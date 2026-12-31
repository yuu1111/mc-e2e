package dev.mce2e.game.server.mixin.v1_14_4;

class BlockItemMixinMethods {
    @org.spongepowered.asm.mixin.Unique
    private static boolean mce2e$placedBlock(InteractionResult result) {
        return result == InteractionResult.SUCCESS;
    }
}
