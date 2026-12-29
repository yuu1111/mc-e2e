package dev.mce2e.bridge120.server.mixin;

import dev.mce2e.bridge120.server.ServerEventSink;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerList.class)
abstract class PlayerListMixin {
    @Inject(method = "broadcastChatMessage(Lnet/minecraft/network/chat/PlayerChatMessage;"
            + "Lnet/minecraft/commands/CommandSourceStack;Lnet/minecraft/network/chat/ChatType$Bound;)V",
            at = @At("RETURN"))
    private void mce2e$say(PlayerChatMessage message, CommandSourceStack source, ChatType.Bound type, CallbackInfo ci) {
        if (source.registryAccess().registryOrThrow(Registries.CHAT_TYPE).getResourceKey(type.chatType())
                .filter(ChatType.SAY_COMMAND::equals).isPresent()) {
            ServerEventSink.chat(source.getTextName(), message.signedContent());
        }
    }

    @Inject(method = "broadcastChatMessage(Lnet/minecraft/network/chat/PlayerChatMessage;"
            + "Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/network/chat/ChatType$Bound;)V",
            at = @At("RETURN"))
    private void mce2e$chat(PlayerChatMessage message, net.minecraft.server.level.ServerPlayer player,
                            ChatType.Bound type, CallbackInfo ci) {
        ServerEventSink.chat(player.getScoreboardName(), message.signedContent());
    }
}
