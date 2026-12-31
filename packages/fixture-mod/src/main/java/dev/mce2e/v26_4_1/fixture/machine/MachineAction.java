package dev.mce2e.v26_4_1.fixture.machine;

import dev.mce2e.fixture.registry.TestModIds;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

record MachineAction(BlockPos pos, String op, int value) implements CustomPacketPayload {
    static final Type<MachineAction> TYPE = new Type<>(Identifier.fromNamespaceAndPath(TestModIds.ID, "machine_action"));
    static final StreamCodec<ByteBuf, MachineAction> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, MachineAction::pos, ByteBufCodecs.stringUtf8(8), MachineAction::op,
            ByteBufCodecs.VAR_INT, MachineAction::value, MachineAction::new);

    @Override
    public Type<MachineAction> type() { return TYPE; }

    void handle(ServerPlayer player) {
        if (!player.isAlive() || player.isSpectator() || !player.mayBuild()) {
            return;
        }
        ServerLevel world = player.level();
        if (!player.isWithinBlockInteractionRange(pos, 0) || !world.isLoaded(pos)
                || !player.mayInteract(world, pos)) {
            return;
        }
        if (world.getBlockEntity(pos) instanceof MachineEntity machine) {
            machine.apply(player, op, value);
        }
    }
}
