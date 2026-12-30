package dev.mce2e.legacy.server.mixin;

import dev.mce2e.legacy.server.TickFreeze;

class GameTestInfoMixin {
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void mce2e$freeze(CallbackInfo ci) {
        GameTestInfo info = (GameTestInfo) (Object) this;
        if (TickFreeze.of(info.getLevel().getServer()).paused()) {
            ci.cancel();
        }
    }
}
