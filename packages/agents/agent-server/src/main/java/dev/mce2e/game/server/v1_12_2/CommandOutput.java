package dev.mce2e.game.server.v1_12_2;

import java.util.List;
import net.minecraft.command.ICommandSender;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.event.HoverEvent;
import net.minecraft.world.World;

final class CommandOutput implements ICommandSender {
    private final MinecraftServer server;
    private final List<String> output;

    CommandOutput(MinecraftServer server, List<String> output) {
        this.server = server;
        this.output = output;
    }

    @Override
    public String getName() {
        return server.getName();
    }

    @Override
    public World getEntityWorld() {
        return ServerBridge.overworld(server);
    }

    @Override
    public boolean canUseCommand(int level, String name) {
        return server.canUseCommand(level, name);
    }

    @Override
    public MinecraftServer getServer() {
        return server;
    }

    @Override
    public void sendMessage(ITextComponent message) {
        output.add(message.getUnformattedText());
        for (ITextComponent child : message.getSiblings()) {
            HoverEvent hover = child.getStyle().getHoverEvent();
            if (hover != null && hover.getAction() == HoverEvent.Action.SHOW_TEXT) {
                output.add(hover.getValue().getUnformattedText());
            }
        }
    }
}
