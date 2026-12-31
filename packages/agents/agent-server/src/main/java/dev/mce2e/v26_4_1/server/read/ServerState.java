package dev.mce2e.v26_4_1.server.read;

import dev.mce2e.protocol.Api;
import dev.mce2e.server.inventory.InventorySlots;
import io.netty.channel.ChannelFuture;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.saveddata.WeatherData;
import net.minecraft.world.level.storage.LevelData;

public final class ServerState {
    private ServerState() {}

    public static Api.ServerState snapshot(MinecraftServer server) {
        ServerLevel overworld = server.overworld();
        WeatherData weather = server.getWeatherData();
        List<String> dimensions = server.levelKeys().stream()
                .map(key -> key.identifier().toString())
                .sorted()
                .toList();
        List<Api.PlayerInfo> players = server.getPlayerList().getPlayers().stream()
                .map(ServerState::playerInfo)
                .toList();
        Map<String, String> gameRules = new LinkedHashMap<>();
        server.getGameRules().availableRules().forEach(rule -> gameRules.put(rule.id(), server.getGameRules().getAsString(rule)));
        LevelData.RespawnData respawn = server.getRespawnData();
        BlockPos spawnPos = respawn.pos();
        return new Api.ServerState(
                server.isDedicatedServer() ? gamePort(server) : 0,
                server.getTickCount(),
                overworld.dimension().identifier().toString(),
                dimensions,
                players,
                new Api.TimeInfo(overworld.getGameTime(), overworld.getOverworldClockTime()),
                new Api.WeatherInfo(
                        weather.isRaining(),
                        weather.isThundering(),
                        overworld.getRainLevel(1.0F),
                        overworld.getThunderLevel(1.0F)
                ),
                overworld.getSeed(),
                worldType(overworld),
                server.getWorldGenSettings().options().generateStructures(),
                server.getWorldGenSettings().options().generateBonusChest(),
                server.getWorldData().getDifficulty().getSerializedName(),
                server.getWorldData().isAllowCommands(),
                server.getWorldData().isHardcore(),
                server.getDefaultGameType().getSerializedName(),
                server.tickRateManager().isFrozen(),
                Map.copyOf(gameRules),
                new Api.SpawnPoint(spawnPos.getX(), spawnPos.getY(), spawnPos.getZ(), respawn.yaw(), respawn.pitch())
        );
    }

    private static int gamePort(MinecraftServer server) {
        List<ChannelFuture> channels = ((dev.mce2e.server.mixin.ConnectionAccess) server.getConnection()).mce2e$channels();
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
            if (noise.stable(NoiseGeneratorSettings.OVERWORLD)) {
                return "normal";
            }
            if (noise.stable(NoiseGeneratorSettings.LARGE_BIOMES)) {
                return "large_biomes";
            }
            if (noise.stable(NoiseGeneratorSettings.AMPLIFIED)) {
                return "amplified";
            }
        }
        return "custom";
    }

    private static Api.PlayerInfo playerInfo(ServerPlayer player) {
        ServerLevel level = player.level();
        Inventory inventory = player.getInventory();
        Map<String, String> items = new LinkedHashMap<>();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (stack.isEmpty()) {
                continue;
            }
            Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());
            String item = id == null ? "unknown" : id.toString();
            items.put(InventorySlots.name(i), stack.getCount() == 1 ? item : item + " " + stack.getCount());
        }
        return new Api.PlayerInfo(
                player.getName().getString(),
                player.getUUID().toString(),
                level.dimension().identifier().toString(),
                player.getX(),
                player.getY(),
                player.getZ(),
                player.getYRot(),
                player.getXRot(),
                player.gameMode.getGameModeForPlayer().getSerializedName(),
                player.getHealth(),
                player.getAttackStrengthScale(0.0F) >= 1.0F,
                player.getFoodData().getFoodLevel(),
                player.getFoodData().getSaturationLevel(),
                inventory.getSelectedSlot(),
                Map.copyOf(items)
        );
    }
}
