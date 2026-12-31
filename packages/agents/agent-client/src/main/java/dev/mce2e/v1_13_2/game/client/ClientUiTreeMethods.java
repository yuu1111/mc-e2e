package dev.mce2e.v1_13_2.game.client;

import dev.mce2e.game.client.mixin.ChildrenAccess;
import dev.mce2e.game.client.mixin.EditAccess;
import net.minecraft.client.gui.GuiDownloadTerrain;
import net.minecraft.client.gui.GuiScreenLoading;

class ClientUiTreeMethods {
    static boolean enabled(GuiEventListener element) {
        if (element instanceof EditBox box) {
            return box.getVisible() && ((EditAccess) box).mce2e$enabled();
        }
        return !(element instanceof AbstractWidget button) || button.enabled && button.visible;
    }

    static boolean interactive(GuiEventListener element) {
        return enabled(element);
    }

    private static boolean visible(GuiEventListener element) {
        return element instanceof EditBox box ? box.getVisible()
                : !(element instanceof AbstractWidget button) || button.visible;
    }

    static Bounds bounds(GuiEventListener element) {
        if (element instanceof EditBox box) {
            EditAccess size = (EditAccess) box;
            return new Bounds(box.x, box.y, size.mce2e$width(), size.mce2e$height());
        }
        if (element instanceof AbstractWidget button) {
            return new Bounds(button.x, button.y, button.getWidth(), ((WidgetAccess) button).mce2e$height());
        }
        return new Bounds(0, 0, 0, 0);
    }

    private static boolean focused(GuiEventListener element) {
        return element instanceof EditBox box ? box.isFocused()
                : element instanceof ContainerEventHandler container && container.getFocused() != null;
    }

    private static List<? extends GuiEventListener> childElements(ContainerEventHandler container) {
        return ((ChildrenAccess) container).mce2e$children();
    }

    static boolean loadingScreen(Class<?> type) {
        return type == GuiScreenLoading.class || type == GuiDownloadTerrain.class;
    }

    static String title(Screen screen) {
        return screenName(screen);
    }

    private static Component component(GuiEventListener element) {
        if (element instanceof AbstractWidget button) {
            String message = button.displayString;
            if (message == null) {
                return null;
            }
            String key = WidgetTranslations.key(message);
            return key == null ? new TextComponent(message) : new TranslatableComponent(key);
        }
        return element instanceof Screen screen ? new TextComponent(title(screen)) : null;
    }
}
