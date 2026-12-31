package dev.mce2e.v26_4_1.server.event;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.minecraft.network.chat.ChatType;

public final class ServerEvents {
    private ServerEvents() {}

    public static void register() {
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
