package dev.mce2e.game.server.v1_14_4_fabric;

import java.util.function.BooleanSupplier;

public interface ChunkTicker {
    void mce2e$tick(BooleanSupplier hasTime);
}
