package dev.mce2e.v1_20_1.fixture;

import io.netty.handler.codec.EncoderException;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

record MachineAction(BlockPos pos, String op, int value) {
    static final ResourceLocation ID = new ResourceLocation(TestMod.ID, "machine_action");
    private static final int MAX_OP_LENGTH = 8;

    void encode(FriendlyByteBuf buf) {
        if (op.length() > MAX_OP_LENGTH) { throw new EncoderException("Machine operation too long"); }
        buf.writeBlockPos(pos);
        buf.writeUtf(op);
        buf.writeVarInt(value);
    }

    static MachineAction decode(FriendlyByteBuf buf) {
        return new MachineAction(buf.readBlockPos(), buf.readUtf(MAX_OP_LENGTH), buf.readVarInt());
    }

    void handle(ServerPlayer player) {
        if (!player.isAlive() || player.isSpectator() || !player.mayBuild()) { return; }
        Level world = player.getCommandSenderWorld();
        if (!inReach(player) || !world.isLoaded(pos) || !world.mayInteract(player, pos)) { return; }
        if (world.getBlockEntity(pos) instanceof MachineEntity machine) {
            machine.apply(player, op, value);
        }
    }

    private boolean inReach(ServerPlayer player) {
        double reach = player.isCreative() ? 5.0 : 4.5;
        Vec3 eye = player.getEyePosition();
        AABB box = new AABB(pos);
        return eye.distanceToSqr(Mth.clamp(eye.x, box.minX, box.maxX),
                Mth.clamp(eye.y, box.minY, box.maxY), Mth.clamp(eye.z, box.minZ, box.maxZ)) < reach * reach;
    }
}
