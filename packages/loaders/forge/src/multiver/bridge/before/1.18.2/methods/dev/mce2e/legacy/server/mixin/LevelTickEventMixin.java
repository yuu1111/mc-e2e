package dev.mce2e.legacy.server.mixin;

import net.minecraftforge.fmllegacy.hooks.BasicEventHooks;

@Mixin(value = BasicEventHooks.class, remap = false)
class LevelTickEventMixin {
    @Inject(method = {"onPreWorldTick", "onPostWorldTick"}, at = @At("HEAD"), cancellable = true, require = 2)
    private static void mce2e$freeze(Level level, CallbackInfo ci);
}
