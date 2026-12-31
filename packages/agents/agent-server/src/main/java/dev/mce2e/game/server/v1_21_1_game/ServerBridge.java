package dev.mce2e.game.server.v1_21_1_game;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.logging.LogUtils;
import dev.mce2e.game.server.mixin.WorldSettingsAccess;
import dev.mce2e.protocol.Api;
import dev.mce2e.protocol.Protocol;
import dev.mce2e.protocol.execution.MainThreadExecutor;
import dev.mce2e.protocol.http.BridgeException;
import dev.mce2e.protocol.http.BridgeHttpServer;
import dev.mce2e.protocol.http.BridgeSettings;
import dev.mce2e.server.read.ServerPacks;
import io.netty.channel.ChannelFuture;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.TestCommand;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetHealthPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.level.storage.WorldData;
import net.minecraft.world.phys.Vec3;

public final class ServerBridge {
    private ServerBridge() {}

    private static BridgeHttpServer active;

    public static synchronized void start(MinecraftServer server) {
        if (active != null) {
            return;
        }
        Path file = server.getServerDirectory().resolve(Protocol.SERVER_DISCOVERY_FILE);
        BridgeSettings settings = BridgeSettings.fromEnvironment("server", Protocol.ENV_SERVER_PREFIX, file);
        BridgeHttpServer bridge = new BridgeHttpServer(settings, "mce2e121", "0.2.0");
        try {
            CommandDispatcher<CommandSourceStack> dispatcher = server.getCommands().getDispatcher();
            if (dispatcher.getRoot().getChild("test") == null) {
                TestCommand.register(dispatcher);
            }
            registerRoutes(bridge, server);
            int port = bridge.start();
            active = bridge;
            LogUtils.getLogger().info("mc-e2e server bridge listening on {}:{} (discovery file: {})", Protocol.HOST, port, file);
        } catch (Exception e) {
            bridge.stop();
            throw new IllegalStateException("Failed to start mc-e2e server bridge", e);
        }
    }

    public static synchronized void stop() {
        if (active == null) {
            return;
        }
        active.stop();
        active = null;
    }

    private static final Map<String, String> RULES = Map.of(
            "advance_time", "doDaylightCycle", "advance_weather", "doWeatherCycle",
            "spawn_mobs", "doMobSpawning", "keep_inventory", "keepInventory",
            "mob_griefing", "mobGriefing", "random_tick_speed", "randomTickSpeed",
            "show_death_messages", "showDeathMessages", "fall_damage", "fallDamage");

    private static void registerRoutes(BridgeHttpServer bridge, MinecraftServer server) {
        MainThreadExecutor mainThread = new MainThreadExecutor(server::execute, Protocol.SERVER_TIMEOUT_MS);
        bridge.register("GET", "/state", request -> state(mainThread, server));
        dev.mce2e.protocol.GameEvents.register(bridge, false);
        bridge.register("GET", "/packs", request -> mainThread.call(() -> ServerPacks.loaded(server)));
        bridge.register("POST", "/gameplay", request -> mainThread.call(() -> gameplay(server, request)));
        bridge.register("POST", "/inspect", request -> mainThread.call(() -> ServerRead.inspect(server, request)));
        bridge.register("POST", "/read", request -> mainThread.call(() -> ServerRead.read(server, request)));
        bridge.register("POST", "/command", request -> command(mainThread, server, request));
        bridge.register("POST", "/fixture/apply", request -> fixture(mainThread, server, request));
        bridge.register("POST", "/save", request -> save(mainThread, server));
    }

    private static Api.ServerState state(MainThreadExecutor mainThread, MinecraftServer server) {
        return mainThread.call(() -> {
            ServerLevel overworld = overworld(server);
            LevelData weather = server.getWorldData().overworldData();
            List<String> dimensions = server.levelKeys().stream()
                    .map(key -> key.location().toString())
                    .sorted()
                    .toList();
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
                    overworld.dimension().location().toString(),
                    dimensions,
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
                    structures(server.getWorldData()),
                    generation(server.getWorldData()).generateBonusChest(),
                    server.getWorldData().getDifficulty().getKey(),
                    server.getWorldData().isAllowCommands(),
                    server.getWorldData().isHardcore(),
                    server.getDefaultGameType().getName(),
                    frozen(server),
                    Map.copyOf(gameRules),
                    new Api.SpawnPoint(spawnPos.getX(), spawnPos.getY(), spawnPos.getZ(), weather.getSpawnAngle(), 0.0F)
            );
        });
    }

    static ServerLevel overworld(MinecraftServer server) {
        return server.overworld();
    }

    static ResourceLocation dimensionId(net.minecraft.world.level.Level level) {
        return level.dimension().location();
    }

    private static boolean grounded(ServerPlayer player) {
        return player.onGround();
    }

    private static void setCommands(MinecraftServer server, boolean enabled) {
        allowCommands(server.getWorldData(), enabled);
    }

    private static void setSpawn(ServerLevel level, BlockPos pos, float yaw) {
        level.setDefaultSpawnPos(pos, yaw);
    }

    private static boolean structures(WorldData data) {
        return generation(data).generateStructures();
    }

    private static net.minecraft.world.level.levelgen.WorldOptions generation(WorldData data) {
        return data.worldGenOptions();
    }

    private static BlockPos blockPosition(double x, double y, double z) {
        return BlockPos.containing(x, y, z);
    }

    private static boolean movePlayer(ServerPlayer player, ServerLevel level, double x, double y, double z, float yaw, float pitch) {
        return player.teleportTo(level, x, y, z, Set.of(), yaw, pitch);
    }

    private static void allowCommands(WorldData data, boolean allowCommands) {
        LevelSettings old = data.getLevelSettings();
        ((WorldSettingsAccess) data).mce2e$settings(new LevelSettings(old.levelName(), old.gameType(),
                old.hardcore(), old.difficulty(), allowCommands, data.getGameRules(), old.getDataConfiguration()));
    }

    private static int gamePort(MinecraftServer server) {
        List<ChannelFuture> channels = ((dev.mce2e.game.server.mixin.ConnectionAccess) server.getConnection()).mce2e$channels();
        synchronized (channels) {
            for (ChannelFuture binding : channels) {
                if (binding.channel().localAddress() instanceof java.net.InetSocketAddress address) {
                    return address.getPort();
                }
            }
        }
        return 0;
    }

    private static String worldType(ServerLevel level) {
        ChunkGenerator generator = level.getChunkSource().getGenerator();
        if (generator instanceof FlatLevelSource flat) {
            return flat.settings().getBiome().is(net.minecraft.world.level.biome.Biomes.THE_VOID) ? "void" : "flat";
        }
        if (generator instanceof NoiseBasedChunkGenerator noise) {
            if (stable(level, noise, NoiseGeneratorSettings.OVERWORLD)) {
                return "normal";
            }
            if (stable(level, noise, NoiseGeneratorSettings.LARGE_BIOMES)) {
                return "large_biomes";
            }
            if (stable(level, noise, NoiseGeneratorSettings.AMPLIFIED)) {
                return "amplified";
            }
        }
        return "custom";
    }

    private static boolean stable(ServerLevel level, NoiseBasedChunkGenerator noise, ResourceKey<NoiseGeneratorSettings> preset) {
        return noise.stable(preset);
    }

    static Inventory inventory(ServerPlayer player) {
        return player.getInventory();
    }

    private static int mainSlots(Inventory inventory) {
        return Inventory.INVENTORY_SIZE;
    }

    private static float yaw(ServerPlayer player) {
        return player.getYRot();
    }

    private static float pitch(ServerPlayer player) {
        return player.getXRot();
    }

    private static boolean canStack(ItemStack stack, ItemStack existing) {
        return ItemStack.isSameItemSameComponents(stack, existing);
    }

    private static Api.PlayerInfo playerInfo(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        Inventory inventory = inventory(player);
        Map<String, String> items = new LinkedHashMap<>();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (stack.isEmpty()) {
                continue;
            }
            ResourceLocation id = itemKey(stack.getItem());
            String item = id == null ? "unknown" : id.toString();
            items.put(slotName(i), stack.getCount() == 1 ? item : item + " " + stack.getCount());
        }
        Vec3 coordinates = player.position();
        return new Api.PlayerInfo(
                playerName(player),
                player.getUUID().toString(),
                dimensionId(level).toString(),
                coordinates.x,
                coordinates.y,
                coordinates.z,
                yaw(player),
                pitch(player),
                player.gameMode.getGameModeForPlayer().getName(),
                player.getHealth(),
                player.getAttackStrengthScale(0.0F) >= 1.0F,
                player.getFoodData().getFoodLevel(),
                player.getFoodData().getSaturationLevel(),
                inventory.selected,
                Map.copyOf(items)
        );
    }

    private static Map<String, Object> gameplay(MinecraftServer server, JsonObject request) {
        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        if (players.size() != 1) {
            return Map.of("success", false, "reason", players.isEmpty() ? "no_player" : "multiple_players");
        }
        ServerPlayer player = players.get(0);
        return switch (requiredString(request, "action")) {
            case "give" -> give(player, request);
            case "teleport" -> teleport(player, request);
            case "position" -> position(player);
            default -> throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Expected give, teleport or position");
        };
    }

    private static Map<String, Object> position(ServerPlayer player) {
        Vec3 coordinates = player.position();
        return Map.of("success", true, "x", coordinates.x, "y", coordinates.y, "z", coordinates.z,
                "grounded", grounded(player));
    }

    private static Map<String, Object> give(ServerPlayer player, JsonObject request) {
        ResourceLocation id = parseKey(requiredString(request, "item"));
        if (id == null || !hasItem(id)) {
            return Map.of("success", false, "reason", "unknown_item");
        }
        ItemStack stack = new ItemStack(item(id));
        if (stack.isEmpty()) {
            return Map.of("success", false, "reason", "empty_item");
        }
        int count = request.has("count") ? requiredInt(request, "count") : 1;
        if (count < 1 || count > stack.getMaxStackSize()) {
            return Map.of("success", false, "reason", "invalid_count");
        }
        Inventory inventory = inventory(player);
        int slot;
        if (request.has("slot")) {
            slot = requiredInt(request, "slot");
            if (slot < 0 || slot >= mainSlots(inventory)) {
                return Map.of("success", false, "reason", "invalid_slot");
            }
        } else {
            slot = inventory.getFreeSlot();
            if (slot < 0) {
                return Map.of("success", false, "reason", "inventory_full");
            }
        }
        ItemStack existing = inventory.getItem(slot);
        if (!existing.isEmpty() && (!canStack(stack, existing)
                || existing.getCount() > stack.getMaxStackSize() - count)) {
            return Map.of("success", false, "reason", "slot_occupied");
        }
        stack.setCount(existing.getCount() + count);
        inventory.setItem(slot, stack);
        inventory.setChanged();
        player.containerMenu.broadcastChanges();
        return Map.of("success", true, "reason", "ok", "item", id.toString(), "count", count, "slot", slot);
    }

    private static Map<String, Object> teleport(ServerPlayer player, JsonObject request) {
        double x = requiredDouble(request, "x");
        double y = requiredDouble(request, "y");
        double z = requiredDouble(request, "z");
        float yaw = optionalFloat(request, "yaw", yaw(player));
        float pitch = optionalFloat(request, "pitch", pitch(player));
        ServerLevel level = player.serverLevel();
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)
                || !Float.isFinite(yaw) || !Float.isFinite(pitch) || Math.abs(pitch) > 90
                || !level.isInWorldBounds(blockPosition(x, y, z))) {
            return Map.of("success", false, "reason", "invalid_destination");
        }
        if (!movePlayer(player, level, x, y, z, yaw, pitch)) {
            return Map.of("success", false, "reason", "teleport_failed");
        }
        Vec3 coordinates = player.position();
        return Map.of("success", true, "reason", "ok", "x", coordinates.x, "y", coordinates.y, "z", coordinates.z,
                "yaw", yaw(player), "pitch", pitch(player));
    }

    private static Api.CommandResult command(MainThreadExecutor mainThread, MinecraftServer server, JsonObject request) {
        String command = requiredString(request, "command");
        if (command.isBlank()) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "'command' must not be empty");
        }
        return mainThread.call(() -> executeCommand(server, command));
    }

    private static Map<String, Object> save(MainThreadExecutor mainThread, MinecraftServer server) {
        return mainThread.call(() -> {
            boolean saved = server.saveEverything(false, true, true);
            return Map.of("saved", saved);
        });
    }

    private static Map<String, Object> fixture(MainThreadExecutor mainThread, MinecraftServer server, JsonObject request) {
        return mainThread.call(() -> {
            applyFixture(server, request);
            return Map.of("applied", true);
        });
    }

    private static void applyFixture(MinecraftServer server, JsonObject request) {
        Long time = optionalLong(request, "time");
        if (time != null && (time < 0 || time > Integer.MAX_VALUE)) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "time must be between 0 and " + Integer.MAX_VALUE);
        }
        JsonObject gamerules = optionalObject(request, "gamerules");
        if (gamerules != null) {
            CompoundTag rules = ruleData(server);
            LinkedHashMap<String, String> values = new LinkedHashMap<String, String>();
            for (Map.Entry<String, JsonElement> entry : gamerules.entrySet()) {
                String key = entry.getKey().replaceFirst("^minecraft:", "");
                String id = RULES.getOrDefault(key, key);
                if (!rules.contains(id)) {
                    throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Unknown gamerule " + key);
                }
                String value = scalarString(entry.getValue(), "gamerules." + entry.getKey());
                if (values.putIfAbsent(id, value) != null) {
                    throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Duplicate gamerule " + id);
                }
            }
            values.forEach((key, value) -> requireCommandSuccessOrAlreadySet(
                    executeCommand(server, "gamerule " + key + " " + value), "gamerule " + key));
        }
        String difficultyName = optionalString(request, "difficulty");
        if (difficultyName != null) {
            setDifficulty(server, difficultyName);
        }
        Boolean allowCommands = optionalBoolean(request, "allowCommands");
        if (allowCommands != null) {
            setCommands(server, allowCommands);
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
            requireCommandSuccessOrAlreadySet(executeCommand(server, "time set " + time), "time set");
        }
        String weather = optionalString(request, "weather");
        if (weather != null) {
            if (!weather.equals("clear") && !weather.equals("rain") && !weather.equals("thunder")) {
                throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "weather must be clear, rain, or thunder");
            }
            requireCommandSuccessOrAlreadySet(executeCommand(server, "weather " + weather), "weather");
        }
        JsonObject spawnPoint = optionalObject(request, "spawnPoint");
        if (spawnPoint != null) {
            int x = requiredInt(spawnPoint, "x");
            int y = requiredInt(spawnPoint, "y");
            int z = requiredInt(spawnPoint, "z");
            float yaw = optionalFloat(spawnPoint, "yaw", 0.0F);
            float pitch = optionalFloat(spawnPoint, "pitch", 0.0F);
            if (pitch != 0.0F) {
                throw BridgeException.badRequest(Protocol.INVALID_REQUEST, server.getServerVersion() + " spawn pitch must be zero");
            }
            setSpawn(overworld(server), new BlockPos(x, y, z), yaw);
        }
        JsonObject player = optionalObject(request, "player");
        JsonArray commands = optionalArray(request, "commands");
        if (commands != null) {
            JsonObject position = player == null ? null : optionalObject(player, "position");
            if (position != null && commands.size() > 0) {
                int cx = (int) Math.floor(requiredDouble(position, "x")) >> 4;
                int cz = (int) Math.floor(requiredDouble(position, "z")) >> 4;
                for (int x = cx - 1; x <= cx + 1; x++) {
                    for (int z = cz - 1; z <= cz + 1; z++) {
                        overworld(server).getChunk(x, z);
                    }
                }
            }
            for (JsonElement element : commands) {
                if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
                    throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "commands must contain strings");
                }
                String command = element.getAsString();
                if (command.isBlank()) {
                    throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "commands must not be blank");
                }
                requireCommandSuccess(executeCommand(server, command), "command");
            }
        }
        if (player != null) {
            applyPlayer(server, player);
        }
        Boolean tickFreeze = optionalBoolean(request, "tickFreeze");
        if (tickFreeze != null) {
            freeze(server, tickFreeze);
        }
    }

    private static void setDifficulty(MinecraftServer server, String difficultyName) {
        Difficulty difficulty = Difficulty.byName(difficultyName);
        if (difficulty == null) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Unknown difficulty '" + difficultyName + "'");
        }
        server.setDifficulty(difficulty, true);
    }

    private static void applyPlayer(MinecraftServer server, JsonObject options) {
        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        if (players.isEmpty()) {
            throw BridgeException.conflict(Protocol.NO_PLAYER, "No player is online");
        }
        JsonObject position = optionalObject(options, "position");
        Double x = position == null ? null : requiredDouble(position, "x");
        Double y = position == null ? null : requiredDouble(position, "y");
        Double z = position == null ? null : requiredDouble(position, "z");
        JsonObject rotation = optionalObject(options, "rotation");
        Float yaw = rotation == null ? null : optionalFloat(rotation, "yaw", 0.0F);
        Float pitch = rotation == null ? null : optionalFloat(rotation, "pitch", 0.0F);
        String gameModeName = optionalString(options, "gameMode");
        GameType gameType = null;
        if (gameModeName != null) {
            gameType = GameType.byName(gameModeName, null);
            if (gameType == null) {
                throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Unknown game mode '" + gameModeName + "'");
            }
        }
        Double healthValue = optionalDouble(options, "health");
        Integer food = optionalInt(options, "food");
        Double saturationValue = optionalDouble(options, "saturation");
        Integer selectedSlot = optionalInt(options, "selectedSlot");
        if (selectedSlot != null && (selectedSlot < 0 || selectedSlot > 8)) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Expected selectedSlot in 0..8");
        }
        JsonObject inventory = optionalObject(options, "inventory");
        Boolean clearInventory = optionalBoolean(options, "clearInventory");
        boolean shouldClear = clearInventory != null ? clearInventory : inventory != null;
        Map<Integer, ItemStack> stacks = new LinkedHashMap<>();
        if (inventory != null) {
            for (Map.Entry<String, JsonElement> entry : inventory.entrySet()) {
                if (!entry.getValue().isJsonPrimitive() || !entry.getValue().getAsJsonPrimitive().isString()) {
                    throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "inventory items must be strings");
                }
                stacks.put(slotIndex(entry.getKey()), parseItem(entry.getValue().getAsString()));
            }
        }
        for (ServerPlayer player : players) {
            if (position != null || rotation != null) {
                Vec3 coordinates = player.position();
                double targetX = x == null ? coordinates.x : x;
                double targetY = y == null ? coordinates.y : y;
                double targetZ = z == null ? coordinates.z : z;
                float targetYaw = yaw == null ? yaw(player) : yaw;
                float targetPitch = pitch == null ? pitch(player) : pitch;
                movePlayer(player, overworld(server), targetX, targetY, targetZ, targetYaw, targetPitch);
            }
            if (gameType != null) {
                player.setGameMode(gameType);
            }
            if (healthValue != null) {
                player.setHealth((float) Math.min(healthValue, player.getMaxHealth()));
            }
            if (food != null) {
                player.getFoodData().setFoodLevel(food);
            }
            if (saturationValue != null) {
                player.getFoodData().setSaturation(saturationValue.floatValue());
            }
            if (shouldClear) {
                inventory(player).clearContent();
            }
            for (Map.Entry<Integer, ItemStack> entry : stacks.entrySet()) {
                inventory(player).setItem(entry.getKey(), entry.getValue().copy());
            }
            if (selectedSlot != null) {
                inventory(player).selected = selectedSlot;
                player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket(selectedSlot));
            }
            if (shouldClear || !stacks.isEmpty()) {
                player.inventoryMenu.broadcastChanges();
            }
            player.connection.send(new ClientboundSetHealthPacket(
                    player.getHealth(),
                    player.getFoodData().getFoodLevel(),
                    player.getFoodData().getSaturationLevel()
            ));
        }
    }

    private static ItemStack parseItem(String itemText) {
        String[] parts = itemText.trim().split("\\s+");
        if (parts.length == 0 || parts.length > 2) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Invalid item '" + itemText + "'");
        }
        ResourceLocation id;
        try {
            id = itemId(parts[0]);
        } catch (RuntimeException e) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Invalid item id '" + parts[0] + "'");
        }
        Item item = item(id);
        if (!hasItem(id)) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Unknown item '" + parts[0] + "'");
        }
        int count = 1;
        if (parts.length == 2) {
            try {
                count = Integer.parseInt(parts[1]);
            } catch (NumberFormatException e) {
                throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Invalid item count '" + parts[1] + "'");
            }
        }
        if (count < 1 || count > 99) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Item count must be between 1 and 99");
        }
        return new ItemStack(item, count);
    }

    private static int slotIndex(String slot) {
        if (slot.startsWith("hotbar.")) {
            return Integer.parseInt(slot.substring("hotbar.".length()));
        }
        if (slot.startsWith("inventory.")) {
            return 9 + Integer.parseInt(slot.substring("inventory.".length()));
        }
        return switch (slot) {
            case "armor.feet" -> 36;
            case "armor.legs" -> 37;
            case "armor.chest" -> 38;
            case "armor.head" -> 39;
            case "offhand" -> 40;
            default -> throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Invalid inventory slot '" + slot + "'");
        };
    }

    private static String slotName(int index) {
        if (index >= 0 && index <= 8) {
            return "hotbar." + index;
        }
        if (index >= 9 && index <= 35) {
            return "inventory." + (index - 9);
        }
        return switch (index) {
            case 36 -> "armor.feet";
            case 37 -> "armor.legs";
            case 38 -> "armor.chest";
            case 39 -> "armor.head";
            case 40 -> "offhand";
            case 41 -> "body";
            case 42 -> "saddle";
            default -> "slot." + index;
        };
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
        perform(server, source, command);
        return new Api.CommandResult(success.get(), result.get(), List.copyOf(output));
    }

    private static void perform(MinecraftServer server, CommandSourceStack source, String command) {
        server.getCommands().performPrefixedCommand(source, command);
    }

    private static JsonArray optionalArray(JsonObject object, String name) {
        JsonElement element = object.get(name);
        if (element == null || element.isJsonNull()) {
            return null;
        }
        if (!element.isJsonArray()) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Field '" + name + "' must be an array");
        }
        return element.getAsJsonArray();
    }

    private static JsonObject optionalObject(JsonObject object, String name) {
        JsonElement element = object.get(name);
        if (element == null || element.isJsonNull()) {
            return null;
        }
        if (!element.isJsonObject()) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Field '" + name + "' must be an object");
        }
        return element.getAsJsonObject();
    }

    private static String optionalString(JsonObject object, String name) {
        JsonElement element = object.get(name);
        if (element == null || element.isJsonNull()) {
            return null;
        }
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Field '" + name + "' must be a string");
        }
        return element.getAsString();
    }

    private static Boolean optionalBoolean(JsonObject object, String name) {
        JsonElement element = object.get(name);
        if (element == null || element.isJsonNull()) {
            return null;
        }
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isBoolean()) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Field '" + name + "' must be a boolean");
        }
        return element.getAsBoolean();
    }

    private static Long optionalLong(JsonObject object, String name) {
        JsonElement element = object.get(name);
        if (element == null || element.isJsonNull()) {
            return null;
        }
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Field '" + name + "' must be an integer");
        }
        try {
            return element.getAsBigDecimal().longValueExact();
        } catch (ArithmeticException | NumberFormatException e) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Field '" + name + "' must be an integer");
        }
    }

    private static Integer optionalInt(JsonObject object, String name) {
        JsonElement element = object.get(name);
        if (element == null || element.isJsonNull()) {
            return null;
        }
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Field '" + name + "' must be an integer");
        }
        try {
            return element.getAsBigDecimal().intValueExact();
        } catch (ArithmeticException | NumberFormatException e) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Field '" + name + "' must be an integer");
        }
    }

    static int requiredInt(JsonObject object, String name) {
        Integer value = optionalInt(object, name);
        if (value == null) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Missing required integer field '" + name + "'");
        }
        return value;
    }

    private static Double optionalDouble(JsonObject object, String name) {
        JsonElement element = object.get(name);
        if (element == null || element.isJsonNull()) {
            return null;
        }
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Field '" + name + "' must be a number");
        }
        return element.getAsDouble();
    }

    private static double requiredDouble(JsonObject object, String name) {
        Double value = optionalDouble(object, name);
        if (value == null) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Missing required number field '" + name + "'");
        }
        return value;
    }

    private static float optionalFloat(JsonObject object, String name, float defaultValue) {
        Double value = optionalDouble(object, name);
        return value == null ? defaultValue : value.floatValue();
    }

    private static String scalarString(JsonElement element, String context) {
        if (element == null || element.isJsonNull() || !element.isJsonPrimitive()) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, context + " must be a string, number, or boolean");
        }
        return element.getAsString();
    }

    static String requiredString(JsonObject request, String name) {
        String value = optionalString(request, name);
        if (value == null) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Missing required string field '" + name + "'");
        }
        return value;
    }

    static boolean frozen(MinecraftServer server) {
        return server.tickRateManager().isFrozen();
    }

    private static void freeze(MinecraftServer server, boolean value) {
        server.tickRateManager().setFrozen(value);
    }

    private static BlockPos spawn(LevelData weather) {
        return weather.getSpawnPos();
    }

    private static ResourceLocation itemId(String id) {
        return ResourceLocation.parse(id);
    }

    static ResourceLocation itemKey(Item item) {
        return BuiltInRegistries.ITEM.getKey(item);
    }

    static boolean hasItem(ResourceLocation id) {
        return BuiltInRegistries.ITEM.containsKey(id);
    }

    static Item item(ResourceLocation id) {
        return BuiltInRegistries.ITEM.get(id);
    }

    static ResourceLocation parseKey(String value) {
        return ResourceLocation.tryParse(value);
    }

    private static String playerName(ServerPlayer player) {
        return player.getName().getString();
    }

    private static CompoundTag ruleData(MinecraftServer server) {
        return server.getGameRules().createTag();
    }

    static Iterable<ServerLevel> levels(MinecraftServer server) {
        return server.getAllLevels();
    }
}
