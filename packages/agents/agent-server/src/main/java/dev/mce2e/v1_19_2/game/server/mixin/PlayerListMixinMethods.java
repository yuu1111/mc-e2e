package dev.mce2e.v1_19_2.game.server.mixin;

class PlayerListMixinMethods {
    @Inject(method = "broadcastChatMessage(Lnet/minecraft/network/chat/PlayerChatMessage;"
            + "Lnet/minecraft/commands/CommandSourceStack;Lnet/minecraft/network/chat/ChatType$Bound;)V",
            at = @At("RETURN"))
    private void mce2e$say(PlayerChatMessage message, CommandSourceStack source, ChatType.Bound type, CallbackInfo ci) {
        if (source.registryAccess().registryOrThrow(net.minecraft.core.Registry.CHAT_TYPE_REGISTRY).getResourceKey(type.chatType())
                .filter(ChatType.SAY_COMMAND::equals).isPresent()) {
            ServerEventSink.chat(source.getTextName(), message.signedContent().plain());
        }
    }

    @Inject(method = "broadcastChatMessage(Lnet/minecraft/network/chat/PlayerChatMessage;"
            + "Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/network/chat/ChatType$Bound;)V",
            at = @At("RETURN"))
    private void mce2e$chat(PlayerChatMessage message, net.minecraft.server.level.ServerPlayer player,
                            ChatType.Bound type, CallbackInfo ci) {
        ServerEventSink.chat(player.getScoreboardName(), message.signedContent().plain());
    }
}
