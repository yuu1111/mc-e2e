package dev.mce2e.v1_15_2.game.client;

import dev.mce2e.game.client.mixin.WidgetAccess;

class ClientUiTreeMethods {
    static Bounds bounds(GuiEventListener element) {
        if (element instanceof AbstractWidget widget) {
            return new Bounds(widget.x, widget.y, widget.getWidth(), ((WidgetAccess) widget).mce2e$height());
        }
        return new Bounds(0, 0, 0, 0);
    }

    private static Component component(GuiEventListener element) {
        if (element instanceof AbstractWidget widget) {
            String message = widget.getMessage();
            String key = WidgetTranslations.key(message);
            return key == null ? new TextComponent(message) : new TranslatableComponent(key);
        }
        return element instanceof Screen screen ? screen.getTitle() : null;
    }
}
