package dev.mce2e.server;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce2e.protocol.Api;
import dev.mce2e.protocol.BridgeException;
import dev.mce2e.protocol.BridgeHttpServer;
import dev.mce2e.protocol.MainThreadExecutor;
import dev.mce2e.protocol.Protocol;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.WeatherData;

final class ServerBridge {
    private ServerBridge() {}

    static void registerRoutes(BridgeHttpServer bridge, MinecraftServer server) {
        MainThreadExecutor mainThread = new MainThreadExecutor(server::execute, Protocol.SERVER_TIMEOUT_MS);
        bridge.register("GET", "/state", request -> state(mainThread, server));
        bridge.register("POST", "/command", request -> command(mainThread, server, request));
    }

    private static Api.ServerState state(MainThreadExecutor mainThread, MinecraftServer server) {
        return mainThread.call(() -> {
            ServerLevel overworld = server.overworld();
            WeatherData weather = server.getWeatherData();
            List<String> dimensions = server.levelKeys().stream()
                    .map(key -> key.identifier().toString())
                    .sorted()
                    .toList();
            List<Api.PlayerInfo> players = server.getPlayerList().getPlayers().stream()
                    .map(ServerBridge::playerInfo)
                    .toList();
            return new Api.ServerState(
                    server.getTickCount(),
                    overworld.dimension().identifier().toString(),
                    dimensions,
                    players,
                    new Api.TimeInfo(overworld.getGameTime(), overworld.getOverworldClockTime()),
                    new Api.WeatherInfo(
                            weather.isRaining(),
                            weather.isThundering(),
                            overworld.getRainLevel(1.0F),
                            overworld.getThunderLevel(1.0F)
                    ),
                    overworld.getSeed()
            );
        });
    }

    private static Api.PlayerInfo playerInfo(ServerPlayer player) {
        ServerLevel level = player.level();
        return new Api.PlayerInfo(
                player.getName().getString(),
                player.getUUID().toString(),
                level.dimension().identifier().toString(),
                player.getX(),
                player.getY(),
                player.getZ()
        );
    }

    private static Api.CommandResult command(MainThreadExecutor mainThread, MinecraftServer server, JsonObject request) {
        String command = requiredString(request, "command");
        if (command.isBlank()) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "'command' must not be empty");
        }
        return mainThread.call(() -> executeCommand(server, command));
    }

    private static Api.CommandResult executeCommand(MinecraftServer server, String command) {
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

    private static String requiredString(JsonObject request, String name) {
        JsonElement element = request.get(name);
        if (element == null || element.isJsonNull()) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Missing required string field '" + name + "'");
        }
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Field '" + name + "' must be a string");
        }
        return element.getAsString();
    }
}
