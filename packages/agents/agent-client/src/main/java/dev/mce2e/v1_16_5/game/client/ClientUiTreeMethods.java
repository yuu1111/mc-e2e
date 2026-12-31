package dev.mce2e.v1_16_5.game.client;

class ClientUiTreeMethods {
    static boolean enabled(AbstractWidget widget) {
        return widget.active && widget.visible;
    }
}
