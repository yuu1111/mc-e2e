package dev.mce2e.v1_14_4.fabric.game.server;

import java.util.function.BooleanSupplier;

public interface ChunkTicker {
    void mce2e$tick(BooleanSupplier hasTime);
}
