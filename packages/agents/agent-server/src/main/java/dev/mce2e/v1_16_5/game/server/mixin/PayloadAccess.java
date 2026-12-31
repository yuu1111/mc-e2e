package dev.mce2e.v1_16_5.game.server.mixin;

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
