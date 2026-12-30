package dev.mce2e.testmod.machine.v26_4_1_neoforge;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

final class MachineProtocol {
    private MachineProtocol() {}

    static void send(BlockPos pos, String op, int value) {
        ClientPacketDistributor.sendToServer(new MachineAction(pos, op, value));
    }

    static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(MachineAction.TYPE, MachineAction.CODEC, (action, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                action.handle(player);
            }
        });
    }
}
