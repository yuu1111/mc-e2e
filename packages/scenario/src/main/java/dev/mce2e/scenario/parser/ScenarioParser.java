package dev.mce2e.scenario.parser;

import static dev.mce2e.scenario.parser.ScenarioFields.optionalInt;
import static dev.mce2e.scenario.parser.ScenarioFields.optionalString;
import static dev.mce2e.scenario.parser.ScenarioFields.requiredInt;
import static dev.mce2e.scenario.parser.ScenarioFields.requiredString;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import dev.mce2e.scenario.Scenario;
import dev.mce2e.scenario.json.ObservationJson;
import dev.mce2e.scenario.step.ScenarioStep;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class ScenarioParser {
    private ScenarioParser() {}

    public static Scenario parse(Path scenarioFile) throws IOException {
        String text = Files.readString(scenarioFile, StandardCharsets.UTF_8);
        return parse(text, defaultName(scenarioFile));
    }

    public static Scenario parse(String json, String defaultName) {
        JsonElement rootElement;
        try {
            rootElement = ObservationJson.parse(json);
        } catch (JsonParseException e) {
            throw new ScenarioFormatException("Invalid scenario JSON: " + e.getMessage(), e);
        }
        if (!rootElement.isJsonObject()) {
            throw new ScenarioFormatException("Scenario root must be a JSON object");
        }
        JsonObject root = rootElement.getAsJsonObject();
        String name = optionalString(root, "name", "scenario");
        if (name == null || name.isBlank()) {
            name = defaultName;
        }
        String description = optionalString(root, "description", "scenario");
        String fixture = optionalString(root, "fixture", "scenario");
        if (fixture != null && fixture.isBlank()) {
            throw new ScenarioFormatException("scenario: 'fixture' must not be blank");
        }
        String server = optionalString(root, "server", "scenario");
        Scenario.ServerMode serverMode;
        try {
            serverMode = server == null ? Scenario.ServerMode.INTEGRATED : Scenario.ServerMode.parse(server);
        } catch (IllegalArgumentException e) {
            throw new ScenarioFormatException("scenario: " + e.getMessage(), e);
        }
        JsonElement stepsElement = root.get("steps");
        if (stepsElement == null || !stepsElement.isJsonArray()) {
            throw new ScenarioFormatException("'steps' must be a non-empty array");
        }
        JsonArray stepsArray = stepsElement.getAsJsonArray();
        if (stepsArray.isEmpty()) {
            throw new ScenarioFormatException("'steps' must be a non-empty array");
        }
        List<ScenarioStep> steps = new ArrayList<>(stepsArray.size());
        int recorded = -1;
        for (int i = 0; i < stepsArray.size(); i++) {
            JsonElement stepElement = stepsArray.get(i);
            String context = "steps[" + i + "]";
            if (!stepElement.isJsonObject()) {
                throw new ScenarioFormatException(context + " must be a JSON object");
            }
            JsonObject input = stepElement.getAsJsonObject();
            ScenarioStep parsed = StepParser.parseStep(input, context);
            if (parsed.action().equals("record")) {
                String mode = requiredString(input, "mode", context);
                if (mode.equals("start") && recorded < 0) {
                    int fps = optionalInt(input, "fps", 10, context);
                    if (!requiredString(input, "name", context).matches("[a-zA-Z0-9_-]{1,64}") || fps < 1 || fps > 60) {
                        throw new ScenarioFormatException(context + ": invalid recording name or fps");
                    }
                    recorded = 0;
                } else if ((mode.equals("frames") || mode.equals("ticks")) && recorded >= 0) {
                    if (mode.equals("ticks")) {
                        int settle = optionalInt(input, "settleFrames", 2, context);
                        if (settle < 0 || settle > 120) {
                            throw new ScenarioFormatException(context + ": invalid settleFrames");
                        }
                        requiredString(input, "id", context);
                        requiredString(input, "field", context);
                        for (String axis : List.of("x", "y", "z")) {
                            requiredInt(input, axis, context);
                        }
                    }
                    int frames = requiredInt(input, "frames", context);
                    if (frames < 1 || frames > 120 || recorded + frames > 600) {
                        throw new ScenarioFormatException(context + ": invalid recording frame count");
                    }
                    recorded += frames;
                } else if (mode.equals("stop") && recorded > 0) {
                    recorded = -1;
                } else {
                    throw new ScenarioFormatException(context + ": expected record start, frames, stop in order");
                }
            }
            steps.add(parsed);
        }
        if (recorded >= 0) {
            throw new ScenarioFormatException("Missing record stop");
        }
        return new Scenario(name, description, fixture, steps, serverMode);
    }

    public static Path snapshotDirectory(Path scenarioFile) {
        Path absolute = scenarioFile.toAbsolutePath().normalize();
        String baseName = baseName(absolute.getFileName().toString());
        return absolute.getParent().resolve(baseName + "-snapshots");
    }

    private static String defaultName(Path scenarioFile) {
        return baseName(scenarioFile.getFileName().toString());
    }

    private static String baseName(String fileName) {
        int dot = fileName.lastIndexOf('.');
        String base = dot > 0 ? fileName.substring(0, dot) : fileName;
        return base.isBlank() ? "scenario" : base;
    }
}
