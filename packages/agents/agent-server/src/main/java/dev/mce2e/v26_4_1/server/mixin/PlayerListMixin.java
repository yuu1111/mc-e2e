package dev.mce2e.v26_4_1.server.mixin;

import dev.mce2e.server.event.ServerEventSink;
import net.minecraft.commands.CommandSourceStack;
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
            at = @At(value = "INVOKE", shift = At.Shift.AFTER,
                    target = "Lnet/minecraft/server/players/PlayerList;broadcastChatMessage("
                            + "Lnet/minecraft/network/chat/PlayerChatMessage;Ljava/util/function/Predicate;"
                            + "Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/network/chat/ChatType$Bound;)V"))
    private void mce2e$say(PlayerChatMessage message, CommandSourceStack source, ChatType.Bound type, CallbackInfo ci) {
        if (type.chatType().is(ChatType.SAY_COMMAND)) {
            ServerEventSink.chat(source.getTextName(), message.signedContent());
        }
    }
}
