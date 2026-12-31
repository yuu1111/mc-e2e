package dev.mce2e.v1_12_2.game.server.mixin;

interface PayloadAccessMethods {
    @Accessor("channel")
    String mce2e$identifier();
}
