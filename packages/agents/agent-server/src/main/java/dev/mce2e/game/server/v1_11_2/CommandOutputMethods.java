package dev.mce2e.game.server.v1_11_2;

import net.minecraft.command.CommandResultStats;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

class CommandOutputMethods {
    @Override
    public ITextComponent getDisplayName() {
        return server.getDisplayName();
    }

    @Override
    public BlockPos getPosition() {
        return server.getPosition();
    }

    @Override
    public Vec3d getPositionVector() {
        return server.getPositionVector();
    }

    @Override
    public Entity getCommandSenderEntity() {
        return server.getCommandSenderEntity();
    }

    @Override
    public boolean sendCommandFeedback() {
        return server.sendCommandFeedback();
    }

    @Override
    public void setCommandStat(CommandResultStats.Type type, int amount) {
        server.setCommandStat(type, amount);
    }
}
