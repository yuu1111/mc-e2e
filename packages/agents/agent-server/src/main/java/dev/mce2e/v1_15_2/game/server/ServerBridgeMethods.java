package dev.mce2e.v1_15_2.game.server;

import dev.mce2e.game.server.mixin.ServerOptionsAccess;
import net.minecraft.world.level.LevelType;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.dimension.DimensionType;

class ServerBridgeMethods {
    private static Api.ServerState state(MainThreadExecutor mainThread, MinecraftServer server) {
        return mainThread.call(() -> {
            ServerLevel overworld = overworld(server);
            LevelData weather = overworld.getLevelData();
            List<String> dimensions = new ArrayList<>();
            for (ServerLevel level : ServerBridge.levels(server)) {
                dimensions.add(dimensionId(level).toString());
            }
            Collections.sort(dimensions);
            List<Api.PlayerInfo> players = server.getPlayerList().getPlayers().stream()
                    .map(ServerBridge::playerInfo)
                    .toList();
            Map<String, String> gameRules = new LinkedHashMap<>();
            CompoundTag rules = ruleData(server);
            for (String key : rules.getAllKeys()) {
                gameRules.put(key, rules.getString(key));
            }
            RULES.forEach((key, ruleName) -> {
                if (rules.contains(ruleName)) {
                    gameRules.put(key, rules.getString(ruleName));
                }
            });
            BlockPos spawnPos = spawn(weather);
            return new Api.ServerState(
                    server.isDedicatedServer() ? gamePort(server) : 0,
                    server.getTickCount(),
                    dimensionId(overworld).toString(),
                    List.copyOf(dimensions),
                    players,
                    new Api.TimeInfo(overworld.getGameTime(), overworld.getDayTime()),
                    new Api.WeatherInfo(
                            weather.isRaining(),
                            weather.isThundering(),
                            overworld.getRainLevel(1.0F),
                            overworld.getThunderLevel(1.0F)
                    ),
                    overworld.getSeed(),
                    worldType(overworld),
                    structures(weather),
                    ((ServerOptionsAccess) server).mce2e$bonusChest(),
                    difficultyName(weather.getDifficulty()),
                    weather.getAllowCommands(),
                    weather.isHardcore(),
                    server.getDefaultGameType().getName(),
                    frozen(server),
                    Map.copyOf(gameRules),
                    new Api.SpawnPoint(spawnPos.getX(), spawnPos.getY(), spawnPos.getZ(), 0.0F, 0.0F)
            );
        });
    }

    static ServerLevel overworld(MinecraftServer server) {
        return server.getLevel(DimensionType.OVERWORLD);
    }

    static ResourceLocation dimensionId(net.minecraft.world.level.Level level) {
        return DimensionType.getName(level.getDimension().getType());
    }

    private static boolean grounded(ServerPlayer player) {
        return player.onGround;
    }

    private static void setCommands(MinecraftServer server, boolean enabled) {
        for (ServerLevel level : ServerBridge.levels(server)) {
            allowCommands(level.getLevelData(), enabled);
        }
    }

    private static void allowCommands(LevelData data, boolean enabled) {
        data.setAllowCommands(enabled);
    }

    private static void setSpawn(ServerLevel level, BlockPos pos, float yaw) {
        if (yaw != 0.0F) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "1.15.2 spawn yaw must be zero");
        }
        level.setSpawnPos(pos);
    }

    private static boolean structures(LevelData data) {
        return data.isGenerateMapFeatures();
    }

    private static LevelType generation(ServerLevel level) {
        return level.getLevelData().getGeneratorType();
    }

    private static boolean stable(ServerLevel level, LevelType preset) {
        return generation(level) == preset;
    }

    private static String worldType(ServerLevel level) {
        if (level.getChunkSource().getGenerator() instanceof FlatLevelSource flat) {
            return flat.getSettings().getBiome() == Biomes.THE_VOID ? "void" : "flat";
        }
        if (stable(level, LevelType.NORMAL)) {
            return "normal";
        }
        if (stable(level, LevelType.LARGE_BIOMES)) {
            return "large_biomes";
        }
        return stable(level, LevelType.AMPLIFIED) ? "amplified" : "custom";
    }

    static String difficultyName(Difficulty difficulty) {
        return difficulty.getKey();
    }
}
