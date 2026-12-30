package dev.mce2e.legacy.server;

import java.util.UUID;

class CommandOutput {
    private void sendSystemMessage(Component message);

    @Override
    public void sendMessage(Component message, UUID sender) {
        sendSystemMessage(message);
    }
}
