package dev.mce2e.server.action.v26_4_1;

import static dev.mce2e.server.request.RequestFields.requiredString;

import com.google.gson.JsonObject;
import dev.mce2e.protocol.Api;
import dev.mce2e.protocol.Protocol;
import dev.mce2e.protocol.execution.MainThreadExecutor;
import dev.mce2e.protocol.http.BridgeException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;

public final class ServerCommands {
    private ServerCommands() {}

    public static Api.CommandResult handle(MainThreadExecutor mainThread, MinecraftServer server, JsonObject request) {
        String command = requiredString(request, "command");
        if (command.isBlank()) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "'command' must not be empty");
        }
        return mainThread.call(() -> execute(server, command));
    }

    public static Api.CommandResult execute(MinecraftServer server, String command) {
        List<String> output = Collections.synchronizedList(new ArrayList<>());
        AtomicBoolean success = new AtomicBoolean(false);
        AtomicInteger result = new AtomicInteger(0);
        CommandSourceStack base = server.createCommandSourceStack();
        if (base == null) {
            throw BridgeException.conflict(Protocol.NO_SERVER, "Server command source is not available");
        }
        CommandSource collector = new CommandSource() {
            @Override
            public void sendSystemMessage(Component message) {
                output.add(message.getString());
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
        };
        CommandSourceStack source = base.withSource(collector)
                .withCallback((ok, value) -> {
                    success.set(ok);
                    result.set(value);
                });
        server.getCommands().performPrefixedCommand(source, command);
        return new Api.CommandResult(success.get(), result.get(), List.copyOf(output));
    }
}
