package dev.mce2e.v1_20_1.fabric.fixture;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;

final class MachineProtocol {
    private MachineProtocol() {}

    static void send(BlockPos pos, String op, int value) {
        FriendlyByteBuf buf = PacketByteBufs.create();
        new MachineAction(pos, op, value).encode(buf);
        ClientPlayNetworking.send(MachineAction.ID, buf);
    }

    static void register() {
        ServerPlayNetworking.registerGlobalReceiver(MachineAction.ID, (server, player, handler, buf, sender) -> {
            MachineAction action = MachineAction.decode(buf);
            server.execute(() -> action.handle(player));
        });
    }
}
