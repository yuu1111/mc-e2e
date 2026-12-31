package dev.mce2e.v1_20_1.game.server;

import java.util.List;
import net.minecraft.commands.CommandSource;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;

final class CommandOutput implements CommandSource {
    private final List<String> output;

    CommandOutput(List<String> output) {
        this.output = output;
    }

    @Override
    public void sendSystemMessage(Component message) {
        output.add(message.getString());
        for (Component part : message.getSiblings()) {
            HoverEvent hover = part.getStyle().getHoverEvent();
            if (hover == null) {
                continue;
            }
            Component detail = hover.getValue(HoverEvent.Action.SHOW_TEXT);
            if (detail != null) {
                output.add(detail.getString());
            }
        }
    }

    @Override
    public boolean acceptsSuccess() {
        return true;
    }

    @Override
    public boolean acceptsFailure() {
        return true;
    }

    @Override
    public boolean shouldInformAdmins() {
        return false;
    }
}
