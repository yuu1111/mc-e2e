package dev.mce2e.game.server.v1_21_1_advancements;

import net.minecraft.advancements.AdvancementHolder;

class ServerEventSinkMethods {
    public static void advancement(Player player, AdvancementHolder advancement) {
        GameEvents.emit("advancement", Map.of(
                "player", player.getScoreboardName(),
                "advancement", advancement.id().toString()));
    }
}
