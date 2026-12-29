package dev.mce2e.scenario.fixture;

import static dev.mce2e.scenario.fixture.FixtureFields.SAFE_NAME;
import static dev.mce2e.scenario.fixture.FixtureFields.optionalArray;
import static dev.mce2e.scenario.fixture.FixtureFields.optionalBoolean;
import static dev.mce2e.scenario.fixture.FixtureFields.optionalDouble;
import static dev.mce2e.scenario.fixture.FixtureFields.optionalFloat;
import static dev.mce2e.scenario.fixture.FixtureFields.optionalInt;
import static dev.mce2e.scenario.fixture.FixtureFields.optionalLong;
import static dev.mce2e.scenario.fixture.FixtureFields.optionalObject;
import static dev.mce2e.scenario.fixture.FixtureFields.optionalString;
import static dev.mce2e.scenario.fixture.FixtureFields.requiredDouble;
import static dev.mce2e.scenario.fixture.FixtureFields.requiredFloat;
import static dev.mce2e.scenario.fixture.FixtureFields.requiredInt;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

final class RuntimeParser {
    private static final Pattern RULE_NAME = Pattern.compile("(?:[a-z0-9_.-]+:)?[a-z0-9_./-]+");
    private static final Pattern SLOT_NAME = Pattern.compile("hotbar\\.[0-8]|inventory\\.(?:[0-9]|1[0-9]|2[0-6])|armor\\.(?:head|chest|legs|feet)|offhand");
    private static final Pattern ITEM = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+(?:\\s+(?:[1-9]|[1-9][0-9]))?");

    private RuntimeParser() {}

    static WorldFixture.Runtime parseRuntime(JsonObject object) {
        String context = "fixture.runtime";
        Map<String, String> gamerules = new LinkedHashMap<>();
        JsonObject rules = optionalObject(object, "gamerules", context);
        if (rules != null) {
            for (Map.Entry<String, JsonElement> entry : rules.entrySet()) {
                String ruleName = entry.getKey();
                if (!RULE_NAME.matcher(ruleName).matches()) {
                    throw new FixtureFormatException(context + ": invalid gamerule name '" + ruleName + "'");
                }
                String id = ruleName.startsWith("minecraft:") ? ruleName.substring("minecraft:".length()) : ruleName;
                if (gamerules.putIfAbsent(id, scalarString(entry.getValue(), context + ".gamerules." + ruleName)) != null) {
                    throw new FixtureFormatException(context + ": duplicate gamerule '" + id + "'");
                }
            }
        }
        List<String> commands = new ArrayList<>();
        JsonArray commandsArray = optionalArray(object, "commands", context);
        if (commandsArray != null) {
            for (int i = 0; i < commandsArray.size(); i++) {
                JsonElement element = commandsArray.get(i);
                if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
                    throw new FixtureFormatException(context + ".commands[" + i + "]: command must be a string");
                }
                String command = element.getAsString();
                if (command.isBlank()) {
                    throw new FixtureFormatException(context + ".commands[" + i + "]: command must not be blank");
                }
                commands.add(command);
            }
        }
        Long time = optionalLong(object, "time", context);
        if (time != null && (time < 0 || time > Integer.MAX_VALUE)) {
            throw new FixtureFormatException(context + ": 'time' must be between 0 and " + Integer.MAX_VALUE);
        }
        String weatherText = optionalString(object, "weather", context);
        WorldFixture.Weather weather = weatherText == null ? null : FixtureFields.enumValue(weatherText, context, WorldFixture.Weather::parse);
        Boolean tickFreeze = optionalBoolean(object, "tickFreeze", false, context);
        if (!object.has("tickFreeze")) {
            tickFreeze = null;
        }
        JsonObject spawnObject = optionalObject(object, "spawnPoint", context);
        WorldFixture.SpawnPoint spawnPoint = spawnObject == null ? null : parseSpawnPoint(spawnObject);
        JsonObject playerObject = optionalObject(object, "player", context);
        WorldFixture.PlayerOptions player = playerObject == null ? null : parsePlayer(playerObject);
        String difficultyText = optionalString(object, "difficulty", context);
        WorldFixture.Difficulty difficulty = difficultyText == null ? null : FixtureFields.enumValue(difficultyText, context, WorldFixture.Difficulty::parse);
        Boolean allowCommands = optionalBoolean(object, "allowCommands", false, context);
        if (!object.has("allowCommands")) {
            allowCommands = null;
        }
        String defaultGameModeText = optionalString(object, "defaultGameMode", context);
        WorldFixture.PlayerGameMode defaultGameMode = defaultGameModeText == null ? null : FixtureFields.enumValue(defaultGameModeText, context, WorldFixture.PlayerGameMode::parse);
        return new WorldFixture.Runtime(gamerules, commands, time, weather, tickFreeze, spawnPoint, player,
                difficulty, allowCommands, defaultGameMode, packPaths(object, "dataPacks"), packPaths(object, "resourcePacks"));
    }

    private static List<String> packPaths(JsonObject runtime, String key) {
        if (!runtime.has(key)) {
            return List.of();
        }
        String context = "fixture.runtime." + key;
        if (!runtime.get(key).isJsonArray()) {
            throw new FixtureFormatException(context + " must be an array");
        }
        List<String> paths = new ArrayList<>();
        HashSet<String> names = new HashSet<String>();
        for (JsonElement element : runtime.getAsJsonArray(key)) {
            String field = context + "[" + paths.size() + "]";
            if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
                throw new FixtureFormatException(field + " must be a relative path string");
            }
            String path = element.getAsString();
            String[] parts = path.split("/", -1);
            for (String part : parts) {
                if (!SAFE_NAME.matcher(part).matches() || part.endsWith(".")) {
                    throw new FixtureFormatException(field + " must be a safe repository-relative path");
                }
            }
            if (!names.add(parts[parts.length - 1].toLowerCase(Locale.ROOT))) {
                throw new FixtureFormatException(field + " has a duplicate pack name");
            }
            paths.add(path);
        }
        return paths;
    }

    private static WorldFixture.SpawnPoint parseSpawnPoint(JsonObject object) {
        String context = "fixture.runtime.spawnPoint";
        int x = requiredInt(object, "x", context);
        int y = requiredInt(object, "y", context);
        int z = requiredInt(object, "z", context);
        float yaw = optionalFloat(object, "yaw", 0.0F, context);
        float pitch = optionalFloat(object, "pitch", 0.0F, context);
        validateRotation(yaw, pitch, context);
        return new WorldFixture.SpawnPoint(x, y, z, yaw, pitch);
    }

    private static WorldFixture.PlayerOptions parsePlayer(JsonObject object) {
        String context = "fixture.runtime.player";
        Double x = null;
        Double y = null;
        Double z = null;
        JsonObject position = optionalObject(object, "position", context);
        if (position != null) {
            x = requiredDouble(position, "x", context + ".position");
            y = requiredDouble(position, "y", context + ".position");
            z = requiredDouble(position, "z", context + ".position");
        }
        Float yaw = null;
        Float pitch = null;
        JsonObject rotation = optionalObject(object, "rotation", context);
        if (rotation != null) {
            yaw = requiredFloat(rotation, "yaw", context + ".rotation");
            pitch = requiredFloat(rotation, "pitch", context + ".rotation");
            validateRotation(yaw, pitch, context + ".rotation");
        }
        String gameModeText = optionalString(object, "gameMode", context);
        WorldFixture.PlayerGameMode gameMode = gameModeText == null ? null : FixtureFields.enumValue(gameModeText, context, WorldFixture.PlayerGameMode::parse);
        Double healthValue = optionalDouble(object, "health", context);
        Float health = healthValue == null ? null : healthValue.floatValue();
        if (health != null && (health <= 0.0F || health > 1024.0F)) {
            throw new FixtureFormatException(context + ": 'health' must be greater than 0 and at most 1024");
        }
        Integer food = optionalInt(object, "food", context);
        if (food != null && (food < 0 || food > 20)) {
            throw new FixtureFormatException(context + ": 'food' must be between 0 and 20");
        }
        Double saturationValue = optionalDouble(object, "saturation", context);
        Float saturation = saturationValue == null ? null : saturationValue.floatValue();
        if (saturation != null && saturation < 0.0F) {
            throw new FixtureFormatException(context + ": 'saturation' must not be negative");
        }
        Integer selectedSlot = optionalInt(object, "selectedSlot", context);
        if (selectedSlot != null && (selectedSlot < 0 || selectedSlot > 8)) {
            throw new FixtureFormatException(context + ": 'selectedSlot' must be between 0 and 8");
        }
        Map<String, String> inventory = null;
        JsonObject inventoryObject = optionalObject(object, "inventory", context);
        if (inventoryObject != null) {
            inventory = new LinkedHashMap<>();
            for (Map.Entry<String, JsonElement> entry : inventoryObject.entrySet()) {
                String slot = entry.getKey();
                if (!SLOT_NAME.matcher(slot).matches()) {
                    throw new FixtureFormatException(context + ": invalid inventory slot '" + slot + "'");
                }
                if (!entry.getValue().isJsonPrimitive() || !entry.getValue().getAsJsonPrimitive().isString()) {
                    throw new FixtureFormatException(context + ".inventory." + slot + ": item must be a string");
                }
                String item = entry.getValue().getAsString();
                if (!ITEM.matcher(item).matches()) {
                    throw new FixtureFormatException(context + ".inventory." + slot + ": item must be 'namespace:path [count]'");
                }
                inventory.put(slot, item);
            }
        }
        Boolean clearInventory = optionalBoolean(object, "clearInventory", false, context);
        if (!object.has("clearInventory")) {
            clearInventory = null;
        }
        return new WorldFixture.PlayerOptions(x, y, z, yaw, pitch, gameMode, health, food, saturation, inventory, selectedSlot, clearInventory);
    }

    private static void validateRotation(float yaw, float pitch, String context) {
        if (yaw < -180.0F || yaw > 180.0F) {
            throw new FixtureFormatException(context + ": 'yaw' must be between -180 and 180");
        }
        if (pitch < -90.0F || pitch > 90.0F) {
            throw new FixtureFormatException(context + ": 'pitch' must be between -90 and 90");
        }
    }

    private static String scalarString(JsonElement element, String context) {
        if (element == null || element.isJsonNull() || !element.isJsonPrimitive()) {
            throw new FixtureFormatException(context + ": value must be a string, number, or boolean");
        }
        return element.getAsString();
    }
}
