package dev.mce2e.game.client.v1_15_2;

import com.mojang.datafixers.types.JsonOps;

class IntegratedWorldCreatorMethods {
    private static Difficulty difficulty(String name) {
        return Difficulty.byName(name);
    }

    JsonObject create(JsonObject request) {
        String name = string(request, "worldName");
        if (!name.matches("[A-Za-z0-9._-]+") || name.endsWith(".")) {
            throw invalid("worldName");
        }
        String mode = string(request, "gameMode");
        boolean hardcore = mode.equals("HARDCORE");
        GameType gameType = switch (mode) {
            case "SURVIVAL", "HARDCORE" -> GameType.SURVIVAL;
            case "CREATIVE" -> GameType.CREATIVE;
            case "ADVENTURE" -> GameType.ADVENTURE;
            case "SPECTATOR" -> GameType.SPECTATOR;
            default -> throw invalid("gameMode");
        };
        Difficulty difficulty = difficulty(string(request, "difficulty"));
        if (difficulty == null) {
            throw invalid("difficulty");
        }
        WorldType type;
        try {
            type = WorldType.valueOf(string(request, "worldType"));
        } catch (IllegalArgumentException e) {
            throw invalid("worldType");
        }
        long seed = seed(request);
        boolean structures = flag(request, "structures");
        boolean bonusChest = flag(request, "bonusChest");
        boolean allowCheats = flag(request, "allowCheats");
        return mainThread.call(() -> {
            if (!(minecraft.screen instanceof TitleScreen) || minecraft.level != null
                    || minecraft.getSingleplayerServer() != null) {
                throw BridgeException.conflict("WORLD_NOT_IDLE", "World creation requires an idle title screen");
            }
            Path saves = ClientBridge.savesDirectory(minecraft);
            if (Files.isSymbolicLink(saves)) {
                throw BridgeException.conflict("UNSAFE_SAVE_DIRECTORY", "Refusing a linked saves directory");
            }
            try {
                Files.createDirectory(saves.resolve(name));
            } catch (FileAlreadyExistsException e) {
                throw BridgeException.conflict("WORLD_EXISTS", "World directory already exists");
            } catch (IOException e) {
                throw BridgeException.internal("Cannot reserve a new world directory");
            }
            installDataPacks(request, saves.resolve(name));
            LevelSettings settings = new LevelSettings(seed, gameType, structures, hardcore, preset(type));
            createWorld(name, settings, type, hardcore ? Difficulty.HARD : difficulty, bonusChest, allowCheats);
            if (minecraft.getSingleplayerServer() == null) {
                throw BridgeException.internal("Integrated world creation failed; check the client log");
            }
            JsonObject result = new JsonObject();
            result.addProperty("created", true);
            return result;
        });
    }

    private static net.minecraft.world.level.LevelType preset(WorldType type) {
        return switch (type) {
            case NORMAL -> net.minecraft.world.level.LevelType.NORMAL;
            case FLAT, VOID -> net.minecraft.world.level.LevelType.FLAT;
            case LARGE_BIOMES -> net.minecraft.world.level.LevelType.LARGE_BIOMES;
            case AMPLIFIED -> net.minecraft.world.level.LevelType.AMPLIFIED;
        };
    }

    private void installDataPacks(JsonObject request, Path world) {
        if (request.has("dataPacks")) {
            stageDataPacks(request, world);
        }
    }

    private void stageDataPacks(JsonObject request, Path world) {
        if (!request.get("dataPacks").isJsonArray()) {
            throw invalid("dataPacks");
        }
        Path staged = minecraft.gameDirectory.toPath().resolve("datapacks");
        for (JsonElement entry : request.getAsJsonArray("dataPacks")) {
            if (!(entry instanceof JsonPrimitive id) || !id.isString()
                    || !id.getAsString().matches("file/[A-Za-z0-9._-]+") || id.getAsString().endsWith(".")) {
                throw invalid("dataPacks");
            }
        }
        try {
            if (Files.isSymbolicLink(staged) || !Files.isDirectory(staged)) {
                throw invalid("dataPacks");
            }
            Files.move(staged, world.resolve("datapacks"));
        } catch (IOException e) {
            throw BridgeException.internal("Could not install staged data packs");
        }
    }

    private void createWorld(String name, LevelSettings settings, WorldType type, Difficulty difficulty,
                             boolean bonusChest, boolean allowCheats) {
        if (type == WorldType.VOID || type == WorldType.FLAT) {
            settings.setLevelTypeOptions(dimensions(type));
        }
        if (bonusChest) {
            settings.enableStartingBonusItems();
        }
        if (allowCheats) {
            settings.enableSinglePlayerCommands();
        }
        open(name, settings, difficulty);
    }

    private static JsonElement dimensions(WorldType type) {
        FlatLevelGeneratorSettings flat = type == WorldType.VOID ? voidSource() : FlatLevelGeneratorSettings.getDefault();
        return flat.toObject(JsonOps.INSTANCE).getValue();
    }

    private static FlatLevelGeneratorSettings voidSource() {
        FlatLevelGeneratorSettings flat = new FlatLevelGeneratorSettings();
        flat.getLayersInfo().add(new FlatLayerInfo(1, Blocks.AIR));
        flat.setBiome(Biomes.THE_VOID);
        flat.updateLayers();
        return flat;
    }

    private void open(String name, LevelSettings settings, Difficulty difficulty) {
        Difficulty previous = minecraft.options.difficulty;
        try {
            minecraft.options.difficulty = difficulty;
            minecraft.selectLevel(name, name, settings);
        } finally {
            minecraft.options.difficulty = previous;
        }
    }
}
