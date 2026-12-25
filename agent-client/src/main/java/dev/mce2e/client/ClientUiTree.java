package dev.mce2e.client;

import dev.mce2e.protocol.Api;
import dev.mce2e.protocol.BridgeException;
import dev.mce2e.protocol.Protocol;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.Screen;

final class ClientUiTree {
    private ClientUiTree() {}

    record ElementRef(String path, GuiEventListener element, String type, String label) {}

    static Api.ScreenSnapshot snapshot(Screen screen) {
        Api.UiNode root = node(screen, "screen", true, Collections.newSetFromMap(new IdentityHashMap<>()));
        return new Api.ScreenSnapshot(screen.getClass().getSimpleName(), screen.getTitle().getString(), screen.width, screen.height, root);
    }

    private static Api.UiNode node(GuiEventListener element, String path, boolean root, Set<GuiEventListener> visiting) {
        String type = element.getClass().getSimpleName();
        String kind = kind(element);
        String label = label(element);
        int x;
        int y;
        int width;
        int height;
        if (root && element instanceof Screen screen) {
            x = 0;
            y = 0;
            width = screen.width;
            height = screen.height;
        } else {
            ScreenRectangle rectangle = element.getRectangle();
            x = rectangle.left();
            y = rectangle.top();
            width = rectangle.width();
            height = rectangle.height();
        }
        boolean enabled = !(element instanceof AbstractWidget widget) || widget.isActive();
        boolean visible = !(element instanceof AbstractWidget widget) || widget.isVisible();
        boolean focused = element.isFocused();
        String value = element instanceof EditBox editBox ? editBox.getValue() : null;
        List<Api.UiNode> children = List.of();
        if (element instanceof ContainerEventHandler container && visiting.add(element)) {
            try {
                List<? extends GuiEventListener> childElements = container.children();
                List<Api.UiNode> built = new ArrayList<>(childElements.size());
                for (int i = 0; i < childElements.size(); i++) {
                    built.add(node(childElements.get(i), path + "/" + i, false, visiting));
                }
                children = List.copyOf(built);
            } finally {
                visiting.remove(element);
            }
        }
        return new Api.UiNode(path, type, kind, label, x, y, width, height, enabled, visible, focused, value, children);
    }

    private static String kind(GuiEventListener element) {
        if (element instanceof Screen) {
            return "screen";
        }
        if (element instanceof EditBox) {
            return "text_input";
        }
        if (element instanceof AbstractSliderButton) {
            return "slider";
        }
        if (element instanceof AbstractButton) {
            return "button";
        }
        if (element instanceof AbstractWidget) {
            return "widget";
        }
        if (element instanceof ContainerEventHandler) {
            return "container";
        }
        return "element";
    }

    private static String label(GuiEventListener element) {
        if (element instanceof AbstractWidget widget) {
            return widget.getMessage().getString();
        }
        if (element instanceof Screen screen) {
            return screen.getTitle().getString();
        }
        return null;
    }

    static ElementRef resolve(Screen screen, String path, String label) {
        if (path != null) {
            ElementRef ref = findByPath(screen, path);
            if (ref == null) {
                throw BridgeException.notFound(Protocol.ELEMENT_NOT_FOUND, "No element at path '" + path + "'");
            }
            return ref;
        }
        List<ElementRef> matches = findByLabel(screen, label);
        if (matches.isEmpty()) {
            throw BridgeException.notFound(Protocol.ELEMENT_NOT_FOUND, "No element with label '" + label + "'");
        }
        if (matches.size() > 1) {
            List<String> paths = matches.stream().map(ElementRef::path).toList();
            throw BridgeException.unprocessable(Protocol.AMBIGUOUS_TARGET,
                    "Label '" + label + "' matches " + matches.size() + " elements; use a path",
                    Map.of("matches", paths));
        }
        return matches.get(0);
    }

    private static ElementRef findByPath(Screen screen, String path) {
        if (!path.startsWith("screen")) {
            return null;
        }
        if (path.equals("screen")) {
            return ref(screen, "screen");
        }
        String remainder = path.substring("screen".length());
        if (!remainder.startsWith("/")) {
            return null;
        }
        GuiEventListener current = screen;
        String currentPath = "screen";
        String[] segments = remainder.substring(1).split("/", -1);
        for (String segment : segments) {
            if (segment.isEmpty() || !(current instanceof ContainerEventHandler container)) {
                return null;
            }
            int index;
            try {
                index = Integer.parseInt(segment);
            } catch (NumberFormatException e) {
                return null;
            }
            List<? extends GuiEventListener> children = container.children();
            if (index < 0 || index >= children.size()) {
                return null;
            }
            current = children.get(index);
            currentPath = currentPath + "/" + index;
        }
        return ref(current, currentPath);
    }

    private static List<ElementRef> findByLabel(Screen screen, String expectedLabel) {
        List<ElementRef> matches = new ArrayList<>();
        collectByLabel(screen, "screen", expectedLabel, matches, Collections.newSetFromMap(new IdentityHashMap<>()), true);
        return matches;
    }

    private static void collectByLabel(
            GuiEventListener element,
            String path,
            String expectedLabel,
            List<ElementRef> matches,
            Set<GuiEventListener> visiting,
            boolean root
    ) {
        if (!root && expectedLabel.equals(label(element))) {
            matches.add(ref(element, path));
        }
        if (element instanceof ContainerEventHandler container && visiting.add(element)) {
            try {
                List<? extends GuiEventListener> children = container.children();
                for (int i = 0; i < children.size(); i++) {
                    collectByLabel(children.get(i), path + "/" + i, expectedLabel, matches, visiting, false);
                }
            } finally {
                visiting.remove(element);
            }
        }
    }

    private static ElementRef ref(GuiEventListener element, String path) {
        return new ElementRef(path, element, element.getClass().getSimpleName(), label(element));
    }
}
