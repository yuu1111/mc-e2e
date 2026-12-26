package dev.mce2e.testmod;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

final class MachineProtocol {
    private MachineProtocol() {}

    private record Action(BlockPos pos, String op, int value) implements CustomPacketPayload {
        static final Type<Action> TYPE = new Type<>(Identifier.fromNamespaceAndPath(TestMod.ID, "machine_action"));
        static final StreamCodec<ByteBuf, Action> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, Action::pos, ByteBufCodecs.stringUtf8(8), Action::op,
                ByteBufCodecs.VAR_INT, Action::value, Action::new);

        @Override
        public Type<Action> type() { return TYPE; }
    }

    static void send(BlockPos pos, String op, int value) {
        ClientPacketDistributor.sendToServer(new Action(pos, op, value));
    }

    static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(Action.TYPE, Action.CODEC, (action, context) -> {
            if (!(context.player() instanceof ServerPlayer player) || !player.isAlive()
                    || player.isSpectator() || !player.mayBuild()) return;
            var world = player.level();
            BlockPos pos = action.pos();
            if (!player.isWithinBlockInteractionRange(pos, 0) || !world.isLoaded(pos)
                    || !player.mayInteract(world, pos)) return;
            if (world.getBlockEntity(pos) instanceof MachineEntity machine) {
                machine.apply(player, action.op(), action.value());
            }
        });
    }
}
