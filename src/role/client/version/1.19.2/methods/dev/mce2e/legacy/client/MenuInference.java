package dev.mce2e.legacy.client;

class MenuInference {
    private static boolean hovered(AbstractWidget widget) {
        return ((dev.mce2e.legacy.client.mixin.WidgetAccess) widget).mce2e$hovered();
    }
}
