package dev.mce2e.game.server.mixin.v1_12_2;

interface PayloadAccessMethods {
    @Accessor("channel")
    String mce2e$identifier();
}
