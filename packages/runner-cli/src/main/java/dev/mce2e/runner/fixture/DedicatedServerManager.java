package dev.mce2e.runner.fixture;

import com.google.gson.JsonObject;
import dev.mce2e.runner.runtime.BridgeClient;
import dev.mce2e.runner.runtime.ProcessLauncher;
import dev.mce2e.runner.runtime.ProfileManager;
import dev.mce2e.runner.runtime.GameRuntime;
import dev.mce2e.scenario.fixture.WorldFixture;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

public final class DedicatedServerManager {
    private static final String FLAT_CLASSIC_SETTINGS =
            "{\"biome\":\"minecraft:plains\",\"features\":false,\"lakes\":false,\"layers\":[{\"block\":\"minecraft:bedrock\",\"height\":1},{\"block\":\"minecraft:dirt\",\"height\":2},{\"block\":\"minecraft:grass_block\",\"height\":1}],\"structure_overrides\":\"minecraft:villages\"}";
    private static final String VOID_SETTINGS =
            "{\"biome\":\"minecraft:the_void\",\"features\":true,\"lakes\":false,\"layers\":[{\"block\":\"minecraft:air\",\"height\":1}],\"structure_overrides\":[]}";

    private DedicatedServerManager() {}

    public static void prepare(WorldFixture fixture, ProfileManager.PreparedProfile profile, int serverPort) throws IOException {
        Path serverDir = profile.serverGameDir();
        Files.createDirectories(serverDir);
        Files.writeString(serverDir.resolve("eula.txt"), "eula=true" + System.lineSeparator(), StandardCharsets.UTF_8);
        Files.writeString(serverDir.resolve("server.properties"), serverProperties(fixture, serverPort, GameRuntime.selected()), StandardCharsets.UTF_8);
    }

    static String serverProperties(WorldFixture fixture, int serverPort, GameRuntime runtime) {
        WorldFixture.Generation generation = fixture.generation();
        WorldFixture.WorldType worldType = generation == null ? WorldFixture.WorldType.NORMAL : generation.worldType();
        WorldFixture.GameMode gameMode = generation == null ? WorldFixture.GameMode.SURVIVAL : generation.gameMode();
        WorldFixture.Difficulty difficulty = generation == null ? WorldFixture.Difficulty.EASY : generation.difficulty();
        boolean hardcore = generation != null && generation.gameMode().hardcore();
        List<String> lines = new ArrayList<>();
        lines.add("server-port=" + serverPort);
        lines.add("server-ip=127.0.0.1");
        lines.add("online-mode=false");
        lines.add("enforce-secure-profile=false");
        lines.add("white-list=false");
        lines.add("max-players=4");
        lines.add("motd=mc-e2e dedicated server");
        lines.add("pause-when-empty-seconds=0");
        lines.add("spawn-protection=0");
        lines.add("view-distance=4");
        lines.add("simulation-distance=4");
        lines.add("level-name=" + fixture.worldName());
        if (generation != null) {
            if (fixture.runtime() != null && !fixture.runtime().dataPacks().isEmpty()) {
                lines.add("initial-enabled-packs=vanilla," + String.join(",", FixturePacks.ids(fixture.runtime().dataPacks())));
            }
            lines.add("level-seed=" + generation.seed());
            lines.add("level-type=" + levelType(worldType, runtime));
            lines.add("generator-settings=" + generatorSettings(worldType, runtime));
            lines.add("generate-structures=" + generation.structures());
        }
        if (runtime == GameRuntime.MC112 || runtime == GameRuntime.MC113) {
            lines.add("gamemode=" + switch (gameMode) {
                case SURVIVAL, HARDCORE -> 0;
                case CREATIVE -> 1;
                case ADVENTURE -> 2;
                case SPECTATOR -> 3;
            });
            lines.add("difficulty=" + switch (difficulty) {
                case PEACEFUL -> 0;
                case EASY -> 1;
                case NORMAL -> 2;
                case HARD -> 3;
            });
        } else {
            lines.add("gamemode=" + gameMode.gameTypeName());
            lines.add("difficulty=" + difficulty.serializedName());
        }
        lines.add("hardcore=" + hardcore);
        return String.join(System.lineSeparator(), lines) + System.lineSeparator();
    }

    public static boolean bonusChest(WorldFixture fixture) {
        return fixture != null && fixture.generation() != null && fixture.generation().bonusChest();
    }

    public static int gamePort(BridgeClient server) throws IOException {
        int port = server.getState().get("minecraftServerPort").getAsInt();
        if (port < 1 || port > 65535) {
            throw new IOException("Dedicated server has no TCP listener");
        }
        return port;
    }

    public static void stop(BridgeClient server, Process process) {
        if (server != null) {
            try {
                JsonObject request = new JsonObject();
                request.addProperty("command", "stop");
                server.postData("/command", request, 15_000L);
            } catch (RuntimeException e) {
                System.err.println("Could not send stop command to dedicated server: " + e.getMessage());
            }
        }
        if (process == null) {
            return;
        }
        try {
            if (process.waitFor(30, TimeUnit.SECONDS)) {
                return;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        ProcessLauncher.terminate(process);
    }

    private static String levelType(WorldFixture.WorldType worldType, GameRuntime runtime) {
        if (runtime == GameRuntime.MC112 || runtime == GameRuntime.MC113 || runtime == GameRuntime.MC114 || runtime == GameRuntime.MC115
                || runtime == GameRuntime.MC116 || runtime == GameRuntime.MC117) {
            return switch (worldType) {
                case NORMAL -> "default";
                case FLAT, VOID -> "flat";
                case LARGE_BIOMES -> "largebiomes";
                case AMPLIFIED -> "amplified";
            };
        }
        return switch (worldType) {
            case NORMAL -> "minecraft:normal";
            case FLAT, VOID -> "minecraft:flat";
            case LARGE_BIOMES -> "minecraft:large_biomes";
            case AMPLIFIED -> "minecraft:amplified";
        };
    }

    private static String generatorSettings(WorldFixture.WorldType worldType, GameRuntime runtime) {
        if (runtime == GameRuntime.MC112) {
            return switch (worldType) {
                case FLAT -> "3;minecraft:bedrock,2*minecraft:dirt,minecraft:grass;1;";
                case VOID -> "3;minecraft:air;127;";
                default -> "";
            };
        }
        if (runtime == GameRuntime.MC113) {
            return switch (worldType) {
                case FLAT -> "minecraft:bedrock,2*minecraft:dirt,minecraft:grass_block;minecraft:plains;";
                case VOID -> "minecraft:air;minecraft:the_void;";
                default -> "";
            };
        }
        String settings = switch (worldType) {
            case FLAT -> FLAT_CLASSIC_SETTINGS;
            case VOID -> VOID_SETTINGS;
            default -> "{}";
        };
        if ((runtime != GameRuntime.MC114 && runtime != GameRuntime.MC115 && runtime != GameRuntime.MC116 && runtime != GameRuntime.MC117) || settings.equals("{}")) {
            return settings;
        }
        JsonObject flat = com.google.gson.JsonParser.parseString(settings).getAsJsonObject();
        flat.remove("structure_overrides");
        flat.add("structures", runtime == GameRuntime.MC114 || runtime == GameRuntime.MC115 ? new JsonObject()
                : com.google.gson.JsonParser.parseString("{\"structures\":{}}"));
        return flat.toString();
    }
}
