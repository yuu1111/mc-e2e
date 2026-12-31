package dev.mce2e.v1_20_1.game.server.mixin;

import net.minecraft.core.registries.Registries;

class PlayerListMixinMethods {
    @Inject(method = "broadcastChatMessage(Lnet/minecraft/network/chat/PlayerChatMessage;"
            + "Lnet/minecraft/commands/CommandSourceStack;Lnet/minecraft/network/chat/ChatType$Bound;)V",
            at = @At("RETURN"))
    private void mce2e$say(PlayerChatMessage message, CommandSourceStack source, ChatType.Bound type, CallbackInfo ci) {
        if (source.registryAccess().registryOrThrow(Registries.CHAT_TYPE).getResourceKey(type.chatType())
                .filter(ChatType.SAY_COMMAND::equals).isPresent()) {
            ServerEventSink.chat(source.getTextName(), message.signedContent());
        }
    }
}
