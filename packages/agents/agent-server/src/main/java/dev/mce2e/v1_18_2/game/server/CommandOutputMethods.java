package dev.mce2e.v1_18_2.game.server;

import java.util.UUID;

class CommandOutputMethods {
    private void sendSystemMessage(Component message);

    @Override
    public void sendMessage(Component message, UUID sender) {
        sendSystemMessage(message);
    }
}
