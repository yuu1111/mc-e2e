package dev.mce2e.legacy.server.mixin;

class LevelTickEventMixin {
    @Inject(method = {
            "onPreWorldTick(Lnet/minecraft/world/level/Level;Ljava/util/function/BooleanSupplier;)V",
            "onPostWorldTick(Lnet/minecraft/world/level/Level;Ljava/util/function/BooleanSupplier;)V"
    }, at = @At("HEAD"), cancellable = true, require = 2)
    private static void mce2e$freeze(Level level, BooleanSupplier hasTime, CallbackInfo ci);
}
