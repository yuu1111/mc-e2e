package dev.mce2e.v1_12_2.game.server;

import net.minecraft.command.CommandHandler;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.gen.FlatGeneratorInfo;

class ServerBridgeMethods {
    private static void registerServerCommands(MinecraftServer server) {
        registerCommands((CommandHandler) server.getCommandManager());
    }

    private static void registerCommands(CommandHandler handler) {
        TickFreeze.register(handler);
    }

    private static CommandOutput commandSource(MinecraftServer server, List<String> output) {
        return new CommandOutput(server, output);
    }

    private static int perform(MinecraftServer server, CommandOutput source, String command) {
        return server.getCommandManager().executeCommand(source, command);
    }

    private static Api.CommandResult executeCommand(MinecraftServer server, String command) {
        List<String> output = new ArrayList<>();
        int count = perform(server, commandSource(server, output), command);
        return new Api.CommandResult(count > 0, count, List.copyOf(output));
    }

    static ResourceLocation itemKey(Item item) {
        return item.getRegistryName();
    }

    static boolean hasItem(ResourceLocation id) {
        return Item.REGISTRY.containsKey(id);
    }

    static Item item(ResourceLocation id) {
        return Item.REGISTRY.getObject(id);
    }

    static ResourceLocation parseKey(String value) {
        return value.matches("(?:[a-z0-9_.-]+:)?[a-z0-9_./-]+") ? itemId(value) : null;
    }

    private static String playerName(ServerPlayer player) {
        return player.getGameProfile().getName();
    }

    static Iterable<ServerLevel> levels(MinecraftServer server) {
        return java.util.Arrays.asList(server.worlds);
    }

    static ServerLevel overworld(MinecraftServer server) {
        return server.getWorld(0);
    }

    static ResourceLocation dimensionId(net.minecraft.world.level.Level level) {
        switch (level.provider.getDimension()) {
            case 0: return itemId("minecraft:overworld");
            case -1: return itemId("minecraft:the_nether");
            case 1: return itemId("minecraft:the_end");
            default: return itemId(level.provider.getDimensionType().getName());
        }
    }

    private static CompoundTag ruleData(MinecraftServer server) {
        return overworld(server).getGameRules().writeToNBT();
    }

    static String difficultyName(Difficulty difficulty) {
        return difficulty.name().toLowerCase(java.util.Locale.ROOT);
    }

    private static String worldType(ServerLevel level) {
        switch (level.getWorldInfo().getTerrainType().getName()) {
            case "default": return "normal";
            case "flat":
                FlatGeneratorInfo settings = FlatGeneratorInfo.createFlatGeneratorFromString(level.getWorldInfo().getGeneratorOptions());
                return settings.getBiome() == Biome.getIdForBiome(Biomes.VOID) ? "void" : "flat";
            case "largeBiomes": return "large_biomes";
            case "amplified": return "amplified";
            default: return "custom";
        }
    }

    private static void loadDestination(ServerLevel level, BlockPos target) {
        level.getChunk(target.getX() >> 4, target.getZ() >> 4);
    }

    private static boolean movePlayer(ServerPlayer player, ServerLevel level, double x, double y, double z, float yaw, float pitch) {
        loadDestination(level, blockPosition(x, y, z));
        if (player.getServerWorld() != level) {
            level.getMinecraftServer().getPlayerList().transferPlayerToDimension(player, level.provider.getDimension(), level.getDefaultTeleporter());
        }
        player.connection.setPlayerLocation(x, y, z, yaw, pitch);
        return player.getServerWorld() == level && player.posX == x && player.posY == y && player.posZ == z;
    }

    private static boolean entityTicking(ServerLevel level, BlockPos target) {
        return level.getChunkProvider().getLoadedChunk(target.getX() >> 4, target.getZ() >> 4) != null;
    }
}
