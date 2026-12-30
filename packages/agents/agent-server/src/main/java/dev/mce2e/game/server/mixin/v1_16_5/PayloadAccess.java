package dev.mce2e.game.server.mixin.v1_16_5;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ServerboundCustomPayloadPacket;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ServerboundCustomPayloadPacket.class)
public interface PayloadAccess {
    @Accessor("identifier")
    ResourceLocation mce2e$identifier();

    @Accessor("data")
    FriendlyByteBuf mce2e$data();
}
