package dev.mce2e.server;

import java.util.Map;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.server.MinecraftServer;

final class GameTestRead {
    private GameTestRead() {}

    static Map<String, ?> list(MinecraftServer server, NbtProjection projection) {
        var tests = new ListTag();
        server.registryAccess().lookupOrThrow(Registries.TEST_INSTANCE).keySet().stream()
                .map(Object::toString).sorted().forEach(id -> tests.add(StringTag.valueOf(id)));
        var state = new CompoundTag();
        state.putInt("matches", tests.size());
        state.put("tests", tests);
        return projection.success(projection.project(state));
    }
}
