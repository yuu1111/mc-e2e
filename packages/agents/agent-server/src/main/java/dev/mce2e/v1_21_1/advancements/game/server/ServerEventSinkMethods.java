package dev.mce2e.v1_21_1.advancements.game.server;

import net.minecraft.advancements.AdvancementHolder;

class ServerEventSinkMethods {
    public static void advancement(Player player, AdvancementHolder advancement) {
        GameEvents.emit("advancement", Map.of(
                "player", player.getScoreboardName(),
                "advancement", advancement.id().toString()));
    }
}
