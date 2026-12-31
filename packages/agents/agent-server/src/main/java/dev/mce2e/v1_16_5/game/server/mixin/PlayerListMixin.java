package dev.mce2e.v1_16_5.game.server.mixin;

import dev.mce2e.game.server.ServerEventSink;
import java.util.UUID;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TranslatableComponent;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerList.class)
abstract class PlayerListMixin {
    @Inject(method = "broadcastMessage", at = @At("RETURN"))
    private void mce2e$chat(Component message, ChatType type, UUID sender, CallbackInfo ci) {
        if (!(message instanceof TranslatableComponent)) {
            return;
        }
        TranslatableComponent translated = (TranslatableComponent) message;
        String key = translated.getKey();
        Object[] args = translated.getArgs();
        if (("chat.type.announcement".equals(key) || "chat.type.text".equals(key))
                && args.length == 2 && args[0] instanceof Component) {
            String text = args[1] instanceof Component ? ((Component) args[1]).getString() : String.valueOf(args[1]);
            ServerEventSink.chat(((Component) args[0]).getString(), text);
        }
    }
}
