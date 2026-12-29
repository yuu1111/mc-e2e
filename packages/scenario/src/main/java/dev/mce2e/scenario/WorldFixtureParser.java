package dev.mce2e.scenario;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

public final class WorldFixtureParser {
    private static final Pattern SAFE_NAME = Pattern.compile("[A-Za-z0-9._-]+");
    private static final Pattern RULE_NAME = Pattern.compile("(?:[a-z0-9_.-]+:)?[a-z0-9_./-]+");
    private static final Pattern SLOT_NAME = Pattern.compile("hotbar\\.[0-8]|inventory\\.(?:[0-9]|1[0-9]|2[0-6])|armor\\.(?:head|chest|legs|feet)|offhand");
    private static final Pattern ITEM = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+(?:\\s+(?:[1-9]|[1-9][0-9]))?");

    private WorldFixtureParser() {}

    public static WorldFixture parse(Path fixtureFile) throws IOException {
        String text = Files.readString(fixtureFile, StandardCharsets.UTF_8);
        return parse(text, defaultName(fixtureFile));
    }

    public static WorldFixture parse(String json, String defaultName) {
        JsonElement rootElement;
        try {
            rootElement = JsonParser.parseString(json);
        } catch (JsonParseException e) {
            throw new FixtureFormatException("Invalid fixture JSON: " + e.getMessage(), e);
        }
        if (!rootElement.isJsonObject()) {
            throw new FixtureFormatException("Fixture root must be a JSON object");
        }
        JsonObject root = rootElement.getAsJsonObject();
        String name = optionalString(root, "name", "fixture");
        if (name == null || name.isBlank()) {
            name = defaultName;
        }
        String description = optionalString(root, "description", "fixture");
        String sourceText = requiredString(root, "source", "fixture");
        WorldFixture.Source source;
        try {
            source = WorldFixture.Source.parse(sourceText);
        } catch (IllegalArgumentException e) {
            throw new FixtureFormatException("fixture: " + e.getMessage(), e);
        }
        String worldName = requiredString(root, "worldName", "fixture");
        requireSafeName(worldName, "worldName", "fixture");
        String template = optionalString(root, "template", "fixture");
        String existingWorld = optionalString(root, "existingWorld", "fixture");
        boolean acknowledgeDestructive = optionalBoolean(root, "acknowledgeDestructive", false, "fixture");
        JsonObject generationObject = optionalObject(root, "generation", "fixture");
        JsonObject runtimeObject = optionalObject(root, "runtime", "fixture");

        WorldFixture.Generation generation = null;
        switch (source) {
            case NEW -> {
                if (template != null || existingWorld != null || acknowledgeDestructive) {
                    throw new FixtureFormatException("fixture: source=new must not set template, existingWorld, or acknowledgeDestructive");
                }
                if (generationObject == null) {
                    throw new FixtureFormatException("fixture: source=new requires 'generation'");
                }
                generation = parseGeneration(generationObject);
            }
            case TEMPLATE -> {
                if (generationObject != null) {
                    throw new FixtureFormatException("fixture: source=template must not set 'generation'");
                }
                if (existingWorld != null || acknowledgeDestructive) {
                    throw new FixtureFormatException("fixture: source=template must not set existingWorld or acknowledgeDestructive");
                }
                if (template == null) {
                    throw new FixtureFormatException("fixture: source=template requires 'template'");
                }
                requireSafeName(template, "template", "fixture");
            }
            case EXISTING -> {
                if (generationObject != null || template != null) {
                    throw new FixtureFormatException("fixture: source=existing must not set generation or template");
                }
                if (existingWorld == null) {
                    throw new FixtureFormatException("fixture: source=existing requires 'existingWorld'");
                }
                if (!acknowledgeDestructive) {
                    throw new FixtureFormatException("fixture: source=existing requires acknowledgeDestructive=true");
                }
            }
        }

        WorldFixture.Runtime runtime = runtimeObject == null ? null : parseRuntime(runtimeObject);
        boolean hudStabilize = !root.has("hudStabilize") || requiredBoolean(root, "hudStabilize", "fixture");
        return new WorldFixture(name, description, source, worldName, template, existingWorld,
                acknowledgeDestructive, generation, runtime, hudStabilize);
    }

    private static WorldFixture.Generation parseGeneration(JsonObject object) {
        String context = "fixture.generation";
        long seed = requiredLong(object, "seed", context);
        WorldFixture.WorldType worldType = parseWorldType(requiredString(object, "worldType", context), context);
        boolean structures = requiredBoolean(object, "structures", context);
        boolean bonusChest = requiredBoolean(object, "bonusChest", context);
        WorldFixture.GameMode gameMode = parseGameMode(requiredString(object, "gameMode", context), context);
        WorldFixture.Difficulty difficulty = parseDifficulty(requiredString(object, "difficulty", context), context);
        boolean allowCheats = requiredBoolean(object, "allowCheats", context);
        return new WorldFixture.Generation(seed, worldType, structures, bonusChest, gameMode, difficulty, allowCheats);
    }

    private static WorldFixture.Runtime parseRuntime(JsonObject object) {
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
        WorldFixture.Weather weather = weatherText == null ? null : parseWeather(weatherText, context);
        Boolean tickFreeze = optionalBoolean(object, "tickFreeze", false, context);
        if (!object.has("tickFreeze")) {
            tickFreeze = null;
        }
        JsonObject spawnObject = optionalObject(object, "spawnPoint", context);
        WorldFixture.SpawnPoint spawnPoint = spawnObject == null ? null : parseSpawnPoint(spawnObject);
        JsonObject playerObject = optionalObject(object, "player", context);
        WorldFixture.PlayerOptions player = playerObject == null ? null : parsePlayer(playerObject);
        String difficultyText = optionalString(object, "difficulty", context);
        WorldFixture.Difficulty difficulty = difficultyText == null ? null : parseDifficulty(difficultyText, context);
        Boolean allowCommands = optionalBoolean(object, "allowCommands", false, context);
        if (!object.has("allowCommands")) {
            allowCommands = null;
        }
        String defaultGameModeText = optionalString(object, "defaultGameMode", context);
        WorldFixture.PlayerGameMode defaultGameMode = defaultGameModeText == null ? null : parsePlayerGameMode(defaultGameModeText, context);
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
        WorldFixture.PlayerGameMode gameMode = gameModeText == null ? null : parsePlayerGameMode(gameModeText, context);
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

    private static WorldFixture.WorldType parseWorldType(String value, String context) {
        try {
            return WorldFixture.WorldType.parse(value);
        } catch (IllegalArgumentException e) {
            throw new FixtureFormatException(context + ": " + e.getMessage(), e);
        }
    }

    private static WorldFixture.GameMode parseGameMode(String value, String context) {
        try {
            return WorldFixture.GameMode.parse(value);
        } catch (IllegalArgumentException e) {
            throw new FixtureFormatException(context + ": " + e.getMessage(), e);
        }
    }

    private static WorldFixture.Difficulty parseDifficulty(String value, String context) {
        try {
            return WorldFixture.Difficulty.parse(value);
        } catch (IllegalArgumentException e) {
            throw new FixtureFormatException(context + ": " + e.getMessage(), e);
        }
    }

    private static WorldFixture.Weather parseWeather(String value, String context) {
        try {
            return WorldFixture.Weather.parse(value);
        } catch (IllegalArgumentException e) {
            throw new FixtureFormatException(context + ": " + e.getMessage(), e);
        }
    }

    private static WorldFixture.PlayerGameMode parsePlayerGameMode(String value, String context) {
        try {
            return WorldFixture.PlayerGameMode.parse(value);
        } catch (IllegalArgumentException e) {
            throw new FixtureFormatException(context + ": " + e.getMessage(), e);
        }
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

    private static void requireSafeName(String value, String field, String context) {
        if (!SAFE_NAME.matcher(value).matches() || value.equals(".") || value.equals("..")) {
            throw new FixtureFormatException(context + ": '" + field + "' must match [A-Za-z0-9._-]+");
        }
    }

    private static JsonArray optionalArray(JsonObject object, String name, String context) {
        JsonElement element = object.get(name);
        if (element == null || element.isJsonNull()) {
            return null;
        }
        if (!element.isJsonArray()) {
            throw new FixtureFormatException(context + ": '" + name + "' must be an array");
        }
        return element.getAsJsonArray();
    }

    private static JsonObject optionalObject(JsonObject object, String name, String context) {
        JsonElement element = object.get(name);
        if (element == null || element.isJsonNull()) {
            return null;
        }
        if (!element.isJsonObject()) {
            throw new FixtureFormatException(context + ": '" + name + "' must be an object");
        }
        return element.getAsJsonObject();
    }

    private static String requiredString(JsonObject object, String name, String context) {
        String value = optionalString(object, name, context);
        if (value == null || value.isBlank()) {
            throw new FixtureFormatException(context + ": missing required string '" + name + "'");
        }
        return value;
    }

    private static String optionalString(JsonObject object, String name, String context) {
        JsonElement element = object.get(name);
        if (element == null || element.isJsonNull()) {
            return null;
        }
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            throw new FixtureFormatException(context + ": '" + name + "' must be a string");
        }
        return element.getAsString();
    }

    private static boolean requiredBoolean(JsonObject object, String name, String context) {
        JsonElement element = object.get(name);
        if (element == null || element.isJsonNull()) {
            throw new FixtureFormatException(context + ": missing required boolean '" + name + "'");
        }
        return asBoolean(element, name, context);
    }

    private static boolean optionalBoolean(JsonObject object, String name, boolean defaultValue, String context) {
        JsonElement element = object.get(name);
        if (element == null || element.isJsonNull()) {
            return defaultValue;
        }
        return asBoolean(element, name, context);
    }

    private static boolean asBoolean(JsonElement element, String name, String context) {
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isBoolean()) {
            throw new FixtureFormatException(context + ": '" + name + "' must be a boolean");
        }
        return element.getAsBoolean();
    }

    private static long requiredLong(JsonObject object, String name, String context) {
        JsonElement element = object.get(name);
        if (element == null || element.isJsonNull()) {
            throw new FixtureFormatException(context + ": missing required integer '" + name + "'");
        }
        return asLong(element, name, context);
    }

    private static Long optionalLong(JsonObject object, String name, String context) {
        JsonElement element = object.get(name);
        if (element == null || element.isJsonNull()) {
            return null;
        }
        return asLong(element, name, context);
    }

    private static long asLong(JsonElement element, String name, String context) {
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            throw new FixtureFormatException(context + ": '" + name + "' must be an integer");
        }
        try {
            return element.getAsBigDecimal().longValueExact();
        } catch (ArithmeticException | NumberFormatException e) {
            throw new FixtureFormatException(context + ": '" + name + "' must be an integer", e);
        }
    }

    private static int requiredInt(JsonObject object, String name, String context) {
        JsonElement element = object.get(name);
        if (element == null || element.isJsonNull()) {
            throw new FixtureFormatException(context + ": missing required integer '" + name + "'");
        }
        return asInt(element, name, context);
    }

    private static Integer optionalInt(JsonObject object, String name, String context) {
        JsonElement element = object.get(name);
        if (element == null || element.isJsonNull()) {
            return null;
        }
        return asInt(element, name, context);
    }

    private static int asInt(JsonElement element, String name, String context) {
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            throw new FixtureFormatException(context + ": '" + name + "' must be an integer");
        }
        try {
            return element.getAsBigDecimal().intValueExact();
        } catch (ArithmeticException | NumberFormatException e) {
            throw new FixtureFormatException(context + ": '" + name + "' must be an integer", e);
        }
    }

    private static double requiredDouble(JsonObject object, String name, String context) {
        JsonElement element = object.get(name);
        if (element == null || element.isJsonNull()) {
            throw new FixtureFormatException(context + ": missing required number '" + name + "'");
        }
        return asDouble(element, name, context);
    }

    private static Double optionalDouble(JsonObject object, String name, String context) {
        JsonElement element = object.get(name);
        if (element == null || element.isJsonNull()) {
            return null;
        }
        return asDouble(element, name, context);
    }

    private static float requiredFloat(JsonObject object, String name, String context) {
        return (float) requiredDouble(object, name, context);
    }

    private static float optionalFloat(JsonObject object, String name, float defaultValue, String context) {
        Double value = optionalDouble(object, name, context);
        return value == null ? defaultValue : value.floatValue();
    }

    private static double asDouble(JsonElement element, String name, String context) {
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            throw new FixtureFormatException(context + ": '" + name + "' must be a number");
        }
        double value = element.getAsDouble();
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            throw new FixtureFormatException(context + ": '" + name + "' must be finite");
        }
        return value;
    }

    private static String defaultName(Path fixtureFile) {
        String fileName = fixtureFile.getFileName().toString();
        int dot = fileName.lastIndexOf('.');
        String base = dot > 0 ? fileName.substring(0, dot) : fileName;
        return base.isBlank() ? "fixture" : base;
    }
}
