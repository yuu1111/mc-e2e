package dev.mce2e.game.client.v1_16_5;

class ClientUiTreeMethods {
    static boolean enabled(AbstractWidget widget) {
        return widget.active && widget.visible;
    }
}
