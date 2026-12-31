package dev.mce2e.game.server.mixin.v1_12_2;

class ServerLevelMixinMethods {
    @Unique
    private static boolean mce2e$paused(WorldServer level) {
        return TickFreeze.of(level.getMinecraftServer()).paused();
    }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void mce2e$freeze(CallbackInfo ci) {
        WorldServer level = (WorldServer) (Object) this;
        if (mce2e$paused(level)) {
            level.getChunkProvider().tick();
            level.getPlayerChunkMap().tick();
            ci.cancel();
        }
    }

    @Inject(method = "updateEntities", at = @At("HEAD"), cancellable = true)
    private void mce2e$freezeEntities(CallbackInfo ci);

    @Unique
    private static void mce2e$tickRoot(WorldServer level, Entity root) {
        if (!root.isDead) {
            level.updateEntity(root);
        }
    }
}
