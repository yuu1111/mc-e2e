package dev.mce2e.game.server.v1_18_2;

import java.util.UUID;

class CommandOutputMethods {
    private void sendSystemMessage(Component message);

    @Override
    public void sendMessage(Component message, UUID sender) {
        sendSystemMessage(message);
    }
}
