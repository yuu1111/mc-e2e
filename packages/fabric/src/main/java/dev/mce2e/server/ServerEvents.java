package dev.mce2e.server;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.minecraft.network.chat.ChatType;

final class ServerEvents {
    private ServerEvents() {}

    static void register() {
        ServerMessageEvents.CHAT_MESSAGE.register((message, sender, type) -> {
            if (type.chatType().is(ChatType.CHAT)) {
                ServerEventSink.chat(sender.getScoreboardName(), message.decoratedContent().getString());
            }
        });
        ServerLivingEntityEvents.AFTER_DEATH.register(ServerEventSink::death);
        PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) ->
                ServerEventSink.broken(pos, state));
    }
}
