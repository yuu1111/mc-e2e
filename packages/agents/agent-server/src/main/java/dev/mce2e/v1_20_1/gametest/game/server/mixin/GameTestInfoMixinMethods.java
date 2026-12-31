package dev.mce2e.v1_20_1.gametest.game.server.mixin;

import dev.mce2e.game.server.TickFreeze;

class GameTestInfoMixinMethods {
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void mce2e$freeze(CallbackInfo ci) {
        GameTestInfo info = (GameTestInfo) (Object) this;
        if (TickFreeze.of(info.getLevel().getServer()).paused()) {
            ci.cancel();
        }
    }
}
