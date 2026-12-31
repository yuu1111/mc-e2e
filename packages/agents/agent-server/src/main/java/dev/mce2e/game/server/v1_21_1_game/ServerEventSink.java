package dev.mce2e.game.server.v1_21_1_game;

import dev.mce2e.protocol.GameEvents;
import java.util.Map;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.state.BlockState;

public final class ServerEventSink {
    private ServerEventSink() {}

    public static void chat(String sender, String message) {
        GameEvents.emit("chat", Map.of("sender", sender, "message", message));
    }

    public static void damage(LivingEntity entity, DamageSource source, float amount) {
        GameEvents.emit("damage", Map.of(
                "entity", ServerRead.entityName(entity),
                "uuid", entity.getUUID().toString(),
                "source", damageType(source),
                "amount", amount));
    }

    public static void death(LivingEntity entity, DamageSource source) {
        GameEvents.emit("death", Map.of(
                "entity", ServerRead.entityName(entity),
                "uuid", entity.getUUID().toString(),
                "source", damageType(source)));
    }

    public static void placed(BlockPos pos, BlockState state) {
        block("block_place", pos, state);
    }

    public static void broken(BlockPos pos, BlockState state) {
        block("block_break", pos, state);
    }

    private static void block(String type, BlockPos pos, BlockState state) {
        GameEvents.emit(type, Map.of(
                "x", pos.getX(), "y", pos.getY(), "z", pos.getZ(),
                "block", blockName(state)));
    }

    public static void pickup(Player player, Item item, int count) {
        GameEvents.emit("item_pickup", Map.of(
                "player", player.getScoreboardName(),
                "item", ServerBridge.itemKey(item).toString(),
                "count", count));
    }

    public static void advancement(Player player, AdvancementHolder advancement) {
        GameEvents.emit("advancement", Map.of(
                "player", player.getScoreboardName(),
                "advancement", advancement.id().toString()));
    }

    private static String damageType(DamageSource source) {
        return source.typeHolder().getRegisteredName();
    }

    private static String blockName(BlockState state) {
        return BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
    }
}
