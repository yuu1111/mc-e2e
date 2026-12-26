package dev.mce2e.server;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.minecraft.network.chat.ChatType;

final class ServerEvents {
    private ServerEvents() {}

    static void register() {
        ServerMessageEvents.CHAT_MESSAGE.register((message, sender, type) -> {
            // Player commands also reach CHAT_MESSAGE, so accepting every type would duplicate /say.
            if (type.chatType().is(ChatType.CHAT)) {
                ServerEventSink.chat(sender.getScoreboardName(), message.decoratedContent().getString());
            }
        });
        ServerMessageEvents.COMMAND_MESSAGE.register((message, source, type) -> {
            if (type.chatType().is(ChatType.SAY_COMMAND)) {
                ServerEventSink.chat(source.getTextName(), message.signedContent());
            }
        });
        ServerLivingEntityEvents.AFTER_DEATH.register(ServerEventSink::death);
        PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) ->
                ServerEventSink.broken(pos, state));
    }
}
