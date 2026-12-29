package dev.mce2e.scenario.fixture;

import static dev.mce2e.scenario.fixture.FixtureFields.optionalBoolean;
import static dev.mce2e.scenario.fixture.FixtureFields.optionalObject;
import static dev.mce2e.scenario.fixture.FixtureFields.optionalString;
import static dev.mce2e.scenario.fixture.FixtureFields.requireSafeName;
import static dev.mce2e.scenario.fixture.FixtureFields.requiredBoolean;
import static dev.mce2e.scenario.fixture.FixtureFields.requiredLong;
import static dev.mce2e.scenario.fixture.FixtureFields.requiredString;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public final class WorldFixtureParser {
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

        WorldFixture.Runtime runtime = runtimeObject == null ? null : RuntimeParser.parseRuntime(runtimeObject);
        boolean hudStabilize = !root.has("hudStabilize") || requiredBoolean(root, "hudStabilize", "fixture");
        return new WorldFixture(name, description, source, worldName, template, existingWorld,
                acknowledgeDestructive, generation, runtime, hudStabilize);
    }

    private static WorldFixture.Generation parseGeneration(JsonObject object) {
        String context = "fixture.generation";
        long seed = requiredLong(object, "seed", context);
        WorldFixture.WorldType worldType = FixtureFields.enumValue(requiredString(object, "worldType", context), context, WorldFixture.WorldType::parse);
        boolean structures = requiredBoolean(object, "structures", context);
        boolean bonusChest = requiredBoolean(object, "bonusChest", context);
        WorldFixture.GameMode gameMode = FixtureFields.enumValue(requiredString(object, "gameMode", context), context, WorldFixture.GameMode::parse);
        WorldFixture.Difficulty difficulty = FixtureFields.enumValue(requiredString(object, "difficulty", context), context, WorldFixture.Difficulty::parse);
        boolean allowCheats = requiredBoolean(object, "allowCheats", context);
        return new WorldFixture.Generation(seed, worldType, structures, bonusChest, gameMode, difficulty, allowCheats);
    }

    private static String defaultName(Path fixtureFile) {
        String fileName = fixtureFile.getFileName().toString();
        int dot = fileName.lastIndexOf('.');
        String base = dot > 0 ? fileName.substring(0, dot) : fileName;
        return base.isBlank() ? "fixture" : base;
    }
}
