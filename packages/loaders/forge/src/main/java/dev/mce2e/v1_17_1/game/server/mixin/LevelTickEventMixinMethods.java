package dev.mce2e.v1_17_1.game.server.mixin;

import net.minecraftforge.fmllegacy.hooks.BasicEventHooks;

@Mixin(value = BasicEventHooks.class, remap = false)
class LevelTickEventMixinMethods {
    @Inject(method = {"onPreWorldTick", "onPostWorldTick"}, at = @At("HEAD"), cancellable = true, require = 2)
    private static void mce2e$freeze(Level level, CallbackInfo ci);
}
