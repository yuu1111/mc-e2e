package dev.mce2e.v26_4_1.server.fixture;

import static dev.mce2e.server.request.RequestFields.optionalArray;
import static dev.mce2e.server.request.RequestFields.optionalBoolean;
import static dev.mce2e.server.request.RequestFields.optionalFloat;
import static dev.mce2e.server.request.RequestFields.optionalLong;
import static dev.mce2e.server.request.RequestFields.optionalObject;
import static dev.mce2e.server.request.RequestFields.optionalString;
import static dev.mce2e.server.request.RequestFields.requiredInt;
import static dev.mce2e.server.request.RequestFields.scalarString;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce2e.protocol.Api;
import dev.mce2e.protocol.Protocol;
import dev.mce2e.protocol.http.BridgeException;
import dev.mce2e.server.action.ServerCommands;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.LevelData;

public final class ServerFixture {
    private ServerFixture() {}

    public static Map<String, Object> apply(MinecraftServer server, JsonObject request) {
        applyFixture(server, request);
        return Map.of("applied", true);
    }

    private static void applyFixture(MinecraftServer server, JsonObject request) {
        Long time = optionalLong(request, "time");
        if (time != null && (time < 0 || time > Integer.MAX_VALUE)) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "time must be between 0 and " + Integer.MAX_VALUE);
        }
        JsonObject gamerules = optionalObject(request, "gamerules");
        if (gamerules != null) {
            LinkedHashMap<String, String> values = new LinkedHashMap<String, String>();
            for (Map.Entry<String, JsonElement> entry : gamerules.entrySet()) {
                Identifier id = Identifier.tryParse(entry.getKey());
                if (id == null || id.getPath().isEmpty() || entry.getKey().startsWith(":")) {
                    throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Invalid gamerule name");
                }
                String value = scalarString(entry.getValue(), "gamerules." + entry.getKey());
                if (values.putIfAbsent(id.toShortString(), value) != null) {
                    throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Duplicate gamerule " + id);
                }
            }
            values.forEach((key, value) -> requireCommandSuccessOrAlreadySet(
                    ServerCommands.execute(server, "gamerule " + key + " " + value), "gamerule " + key));
        }
        String difficultyName = optionalString(request, "difficulty");
        if (difficultyName != null) {
            Difficulty difficulty = Difficulty.byName(difficultyName);
            if (difficulty == null) {
                throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Unknown difficulty '" + difficultyName + "'");
            }
            server.setDifficulty(difficulty, true);
        }
        Boolean allowCommands = optionalBoolean(request, "allowCommands");
        if (allowCommands != null) {
            server.getWorldData().setAllowCommands(allowCommands);
        }
        String defaultGameModeName = optionalString(request, "defaultGameMode");
        if (defaultGameModeName != null) {
            GameType gameType = GameType.byName(defaultGameModeName, null);
            if (gameType == null) {
                throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Unknown game mode '" + defaultGameModeName + "'");
            }
            server.setDefaultGameType(gameType);
        }
        if (time != null) {
            requireCommandSuccessOrAlreadySet(ServerCommands.execute(server, "time set " + time), "time set");
        }
        String weather = optionalString(request, "weather");
        if (weather != null) {
            if (!weather.equals("clear") && !weather.equals("rain") && !weather.equals("thunder")) {
                throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "weather must be clear, rain, or thunder");
            }
            requireCommandSuccessOrAlreadySet(ServerCommands.execute(server, "weather " + weather), "weather");
        }
        JsonObject spawnPoint = optionalObject(request, "spawnPoint");
        if (spawnPoint != null) {
            int x = requiredInt(spawnPoint, "x");
            int y = requiredInt(spawnPoint, "y");
            int z = requiredInt(spawnPoint, "z");
            float yaw = optionalFloat(spawnPoint, "yaw", 0.0F);
            float pitch = optionalFloat(spawnPoint, "pitch", 0.0F);
            server.setRespawnData(LevelData.RespawnData.of(server.overworld().dimension(), BlockPos.containing(x, y, z), yaw, pitch));
        }
        JsonArray commands = optionalArray(request, "commands");
        if (commands != null) {
            for (JsonElement element : commands) {
                if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
                    throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "commands must contain strings");
                }
                String command = element.getAsString();
                if (command.isBlank()) {
                    throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "commands must not be blank");
                }
                requireCommandSuccess(ServerCommands.execute(server, command), "command");
            }
        }
        JsonObject player = optionalObject(request, "player");
        if (player != null) {
            PlayerFixture.apply(server, player);
        }
        Boolean tickFreeze = optionalBoolean(request, "tickFreeze");
        if (tickFreeze != null) {
            server.tickRateManager().setFrozen(tickFreeze);
        }
    }

    private static void requireCommandSuccess(Api.CommandResult result, String command) {
        if (!result.success()) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Command '" + command + "' failed: " + String.join("; ", result.output()));
        }
    }

    private static void requireCommandSuccessOrAlreadySet(Api.CommandResult result, String command) {
        if (result.success()) {
            return;
        }
        String output = String.join("; ", result.output());
        if (output.contains("already")) {
            return;
        }
        throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Command '" + command + "' failed: " + output);
    }
}
