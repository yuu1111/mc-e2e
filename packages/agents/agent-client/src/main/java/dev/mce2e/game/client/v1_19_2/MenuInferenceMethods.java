package dev.mce2e.game.client.v1_19_2;

class MenuInferenceMethods {
    private static boolean hovered(AbstractWidget widget) {
        return ((dev.mce2e.game.client.mixin.WidgetAccess) widget).mce2e$hovered();
    }
}
