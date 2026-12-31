package dev.mce2e.game.server.v1_17_1;

import dev.mce2e.game.server.mixin.OverworldBiomeAccess;
import java.util.concurrent.TimeUnit;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.phys.Vec3;

class ServerBridgeMethods {
    private static Map<String, Object> fixture(MainThreadExecutor mainThread, MinecraftServer server, JsonObject request) {
        BlockPos target = mainThread.call(() -> {
            applyFixture(server, request);
            JsonObject player = optionalObject(request, "player");
            JsonObject position = player == null ? null : optionalObject(player, "position");
            return position == null ? null : blockPosition(requiredDouble(position, "x"),
                    requiredDouble(position, "y"), requiredDouble(position, "z"));
        });
        if (target != null) {
            // A full chunk on the client does not imply that the server is ticking its entities.
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
            while (!mainThread.call(() -> entityTicking(overworld(server), target))) {
                if (System.nanoTime() - deadline >= 0) {
                    throw BridgeException.timeout("Fixture target is not entity ticking: " + target);
                }
                try {
                    Thread.sleep(50);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw BridgeException.internal("Interrupted while waiting for the fixture chunk");
                }
            }
        }
        return Map.of("applied", true);
    }

    private static boolean entityTicking(ServerLevel level, BlockPos target) {
        return level.isPositionEntityTicking(target);
    }

    private static boolean movePlayer(ServerPlayer player, ServerLevel level, double x, double y, double z, float yaw, float pitch) {
        level.getChunkSource().addRegionTicket(TicketType.POST_TELEPORT, new ChunkPos(blockPosition(x, y, z)), 1, player.getId());
        player.teleportTo(level, x, y, z, yaw, pitch);
        Vec3 coordinates = player.position();
        return player.getLevel() == level && coordinates.x == x && coordinates.y == y && coordinates.z == z;
    }

    private static Map<String, Object> save(MainThreadExecutor mainThread, MinecraftServer server) {
        return mainThread.call(() -> {
            server.getPlayerList().saveAll();
            return Map.of("saved", server.saveAllChunks(false, true, true));
        });
    }

    private static String worldType(ServerLevel level) {
        ChunkGenerator generator = level.getChunkSource().getGenerator();
        if (generator instanceof FlatLevelSource flat) {
            net.minecraft.core.Registry<net.minecraft.world.level.biome.Biome> biomes = level.registryAccess().registryOrThrow(net.minecraft.core.Registry.BIOME_REGISTRY);
            return biomes.getResourceKey(flat.settings().getBiome()).filter(Biomes.THE_VOID::equals).isPresent() ? "void" : "flat";
        }
        if (generator instanceof NoiseBasedChunkGenerator noise) {
            if (stable(level, noise, NoiseGeneratorSettings.OVERWORLD)) {
                return noise.getBiomeSource() instanceof OverworldBiomeAccess source && source.mce2e$largeBiomes()
                        ? "large_biomes" : "normal";
            }
            if (stable(level, noise, NoiseGeneratorSettings.AMPLIFIED)) {
                return "amplified";
            }
        }
        return "custom";
    }
}
