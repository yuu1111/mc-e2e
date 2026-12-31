package dev.mce2e.v1_20_1.neoforge.fixture;

import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

final class MachineProtocol {
    private static final String VERSION = "1";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            MachineAction.ID, () -> VERSION, VERSION::equals, VERSION::equals);

    private MachineProtocol() {}

    static void send(BlockPos pos, String op, int value) {
        CHANNEL.sendToServer(new MachineAction(pos, op, value));
    }

    static void register() {
        CHANNEL.registerMessage(0, MachineAction.class, MachineAction::encode, MachineAction::decode, (action, supplier) -> {
            NetworkEvent.Context context = supplier.get();
            ServerPlayer player = context.getSender();
            if (player != null) { context.enqueueWork(() -> action.handle(player)); }
            context.setPacketHandled(true);
        }, Optional.of(NetworkDirection.PLAY_TO_SERVER));
    }
}
