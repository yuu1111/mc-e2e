package dev.mce2e.testmod.machine.v26_4_1_fabric;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;

final class MachineProtocol {
    private MachineProtocol() {}

    static void send(BlockPos pos, String op, int value) {
        ClientPlayNetworking.send(new MachineAction(pos, op, value));
    }

    static void register() {
        PayloadTypeRegistry.serverboundPlay().register(MachineAction.TYPE, MachineAction.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(MachineAction.TYPE,
                (action, context) -> action.handle(context.player()));
    }
}
