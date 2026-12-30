package dev.mce2e.game.server.mixin.v1_18_2;

class LevelTickEventMixinMethods {
    @Inject(method = {
            "onPreWorldTick(Lnet/minecraft/world/level/Level;Ljava/util/function/BooleanSupplier;)V",
            "onPostWorldTick(Lnet/minecraft/world/level/Level;Ljava/util/function/BooleanSupplier;)V"
    }, at = @At("HEAD"), cancellable = true, require = 2)
    private static void mce2e$freeze(Level level, BooleanSupplier hasTime, CallbackInfo ci);
}
