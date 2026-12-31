package dev.mce2e.v1_21_1.neoforge.fixture;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

final class MachineProtocol {
    private MachineProtocol() {}

    static void send(BlockPos pos, String op, int value) {
        PacketDistributor.sendToServer(new MachineAction(pos, op, value));
    }

    static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(MachineAction.TYPE, MachineAction.CODEC, (action, context) -> {
            if (context.player() instanceof ServerPlayer player) { action.handle(player); }
        });
    }
}
