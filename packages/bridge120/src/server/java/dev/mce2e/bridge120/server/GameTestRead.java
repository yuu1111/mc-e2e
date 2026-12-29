package dev.mce2e.bridge120.server;

import java.util.Map;
import net.minecraft.gametest.framework.GameTestRegistry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.server.MinecraftServer;

final class GameTestRead {
    private GameTestRead() {}

    static Map<String, ?> list(MinecraftServer server, NbtProjection projection) {
        ListTag tests = new ListTag();
        GameTestRegistry.getAllTestFunctions().stream()
                .map(test -> test.getTestName()).sorted().forEach(id -> tests.add(StringTag.valueOf(id)));
        CompoundTag state = new CompoundTag();
        state.putInt("matches", tests.size());
        state.put("tests", tests);
        return projection.success(projection.project(state));
    }
}
