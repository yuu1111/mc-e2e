package dev.mce2e.game.server.mixin.v1_15_2;

class PlayerListMixinMethods {
    @Inject(method = "broadcastMessage(Lnet/minecraft/network/chat/Component;Z)V", at = @At("RETURN"))
    private void mce2e$chat(Component message, boolean system, CallbackInfo ci);
}
