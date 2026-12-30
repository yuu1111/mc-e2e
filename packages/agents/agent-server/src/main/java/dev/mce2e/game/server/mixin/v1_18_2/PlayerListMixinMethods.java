package dev.mce2e.game.server.mixin.v1_18_2;

import java.util.UUID;
import java.util.function.Function;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TranslatableComponent;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Unique;

class PlayerListMixinMethods {
    @Inject(method = "broadcastMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/ChatType;Ljava/util/UUID;)V",
            at = @At("RETURN"))
    private void mce2e$say(Component message, ChatType type, UUID sender, CallbackInfo ci) {
        mce2e$publish(message, "chat.type.announcement");
    }

    @Inject(method = "broadcastMessage(Lnet/minecraft/network/chat/Component;Ljava/util/function/Function;"
            + "Lnet/minecraft/network/chat/ChatType;Ljava/util/UUID;)V", at = @At("RETURN"))
    private void mce2e$chat(Component message, Function<ServerPlayer, Component> filter, ChatType type, UUID sender, CallbackInfo ci) {
        mce2e$publish(message, "chat.type.text");
    }

    @Unique
    private static void mce2e$publish(Component message, String key) {
        if (message instanceof TranslatableComponent translated && key.equals(translated.getKey())) {
            Object[] args = translated.getArgs();
            if (args.length == 2 && args[0] instanceof Component name) {
                ServerEventSink.chat(name.getString(), args[1] instanceof Component text ? text.getString() : String.valueOf(args[1]));
            }
        }
    }
}
