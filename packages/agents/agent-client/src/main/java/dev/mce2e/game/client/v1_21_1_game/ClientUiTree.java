package dev.mce2e.game.client.v1_21_1_game;

import dev.mce2e.protocol.Api;
import dev.mce2e.protocol.Protocol;
import dev.mce2e.protocol.SemanticUi;
import dev.mce2e.protocol.http.BridgeException;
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
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentContents;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.network.chat.contents.TranslatableContents;

final class ClientUiTree {
    static boolean enabled(AbstractWidget widget) {
        return widget.isActive();
    }

    private ClientUiTree() {}

    record ElementRef(String path, GuiEventListener element, String type, String label) {}

    record Bounds(int left, int top, int width, int height) {}

    static Bounds bounds(GuiEventListener element) {
        ScreenRectangle rect = element.getRectangle();
        return new Bounds(rect.left(), rect.top(), rect.width(), rect.height());
    }

    private static boolean focused(GuiEventListener element) {
        return element.isFocused();
    }

    static String title(Screen screen) {
        return screen.getTitle().getString();
    }

    private static List<? extends GuiEventListener> childElements(ContainerEventHandler container) {
        return container.children();
    }

    static boolean interactive(GuiEventListener element) {
        return !(element instanceof AbstractWidget widget) || enabled(widget);
    }

    private static boolean visible(GuiEventListener element) {
        return !(element instanceof AbstractWidget widget) || widget.visible;
    }

    static Api.ScreenSnapshot snapshot(Screen screen) {
        Api.UiNode root = node(screen, "screen", true, Collections.newSetFromMap(new IdentityHashMap<>()));
        return new Api.ScreenSnapshot(ClientUiTree.screenName(screen), title(screen), screen.width, screen.height, root);
    }

    private static Api.UiNode node(GuiEventListener element, String path, boolean root, Set<GuiEventListener> visiting) {
        String type = typeName(element.getClass());
        String kind = kind(element);
        String label = label(element);
        String labelKey = labelKey(element);
        String labelType = labelType(element);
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
            Bounds rectangle = bounds(element);
            x = rectangle.left();
            y = rectangle.top();
            width = rectangle.width();
            height = rectangle.height();
        }
        boolean enabled = interactive(element);
        boolean visible = visible(element);
        boolean focused = focused(element);
        String value = element instanceof EditBox editBox ? editBox.getValue() : null;
        List<Api.UiNode> children = List.of();
        if (element instanceof ContainerEventHandler container && visiting.add(element)) {
            try {
                List<? extends GuiEventListener> childElements = childElements(container);
                List<Api.UiNode> built = new ArrayList<>(childElements.size());
                for (int i = 0; i < childElements.size(); i++) {
                    built.add(node(childElements.get(i), path + "/" + i, false, visiting));
                }
                children = List.copyOf(built);
            } finally {
                visiting.remove(element);
            }
        }
        if (root) {
            ArrayList<Api.UiNode> extended = new ArrayList<>(children);
            for (SemanticUi.Region region : SemanticUi.regions(element)) {
                SemanticUi.Info description = region.info();
                extended.add(new Api.UiNode("virtual/" + description.id(), "Region", "virtual", description.name(),
                        null, "literal", region.x(), region.y(), region.width(), region.height(),
                        description.actionable(), true, false, description.value(), description, List.of()));
            }
            children = List.copyOf(extended);
        }
        SemanticUi.Info info = SemanticUi.read(element);
        if (info != null && (!enabled || !visible) && info.actionable()) {
            info = new SemanticUi.Info(info.id(), info.role(), info.name(), info.state(), info.value(), false);
        }
        return new Api.UiNode(path, type, kind, label, labelKey, labelType, x, y, width, height, enabled, visible, focused, value, info, children);
    }

    static Api.UiNode semantic(Screen screen, String id) {
        List<Api.UiNode> matches = new ArrayList<>();
        collect(snapshot(screen).root(), id, matches);
        if (matches.size() > 1) {
            throw BridgeException.unprocessable(Protocol.AMBIGUOUS_TARGET, "Duplicate semantic id: " + id);
        }
        return matches.isEmpty() ? null : matches.get(0);
    }

    private static void collect(Api.UiNode node, String id, List<Api.UiNode> matches) {
        if (node.semantic() != null && node.semantic().id().equals(id)) {
            matches.add(node);
        }
        for (Api.UiNode child : node.children()) {
            collect(child, id, matches);
        }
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
        Component component = component(element);
        return component == null ? null : component.getString();
    }

    private static Component component(GuiEventListener element) {
        if (element instanceof AbstractWidget widget) {
            return widget.getMessage();
        }
        if (element instanceof Screen screen) {
            return screen.getTitle();
        }
        return null;
    }

    private static String labelKey(GuiEventListener element) {
        return labelKey(component(element));
    }

    private static String labelKey(Component component) {
        if (component == null) {
            return null;
        }
        String translation = translationKey(component);
        if (translation != null) {
            return translation;
        }
        for (Component sibling : component.getSiblings()) {
            String key = labelKey(sibling);
            if (key != null) {
                return key;
            }
        }
        return null;
    }

    private static String translationKey(Component component) {
        return component.getContents() instanceof TranslatableContents translatable ? translatable.getKey() : null;
    }

    private static String labelType(GuiEventListener element) {
        Component component = component(element);
        return component == null ? null : contentType(component);
    }

    private static String contentType(Component component) {
        ComponentContents contents = component.getContents();
        if (contents instanceof TranslatableContents) {
            return "translatable";
        }
        if (contents instanceof PlainTextContents) {
            return "literal";
        }
        return "other";
    }

    static String screenName(Object screen) {
        Class<?> type = screen.getClass();
        if (type == net.minecraft.client.gui.screens.TitleScreen.class) {
            return "TitleScreen";
        }
        if (type == net.minecraft.client.gui.screens.PauseScreen.class) {
            return "PauseScreen";
        }
        if (type == net.minecraft.client.gui.screens.options.OptionsScreen.class) {
            return "OptionsScreen";
        }
        if (type == net.minecraft.client.gui.screens.inventory.InventoryScreen.class) {
            return "InventoryScreen";
        }
        if (type == net.minecraft.client.gui.screens.inventory.ContainerScreen.class) {
            return "ContainerScreen";
        }
        if (type == net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen.class) {
            return "CreativeModeInventoryScreen";
        }
        if (type == net.minecraft.client.gui.screens.inventory.CraftingScreen.class) {
            return "CraftingScreen";
        }
        if (type == net.minecraft.client.gui.screens.inventory.FurnaceScreen.class) {
            return "FurnaceScreen";
        }
        if (type == net.minecraft.client.gui.screens.worldselection.SelectWorldScreen.class) {
            return "SelectWorldScreen";
        }
        if (type == net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen.class) {
            return "JoinMultiplayerScreen";
        }
        if (type == net.minecraft.client.gui.screens.ChatScreen.class) {
            return "ChatScreen";
        }
        if (loadingScreen(type)) {
            return "LoadingOverlay";
        }
        return type.getSimpleName();
    }

    private static boolean loadingScreen(Class<?> type) {
        return type == net.minecraft.client.gui.screens.LoadingOverlay.class;
    }

    static String typeName(Class<?> type) {
        Class<?> named = type;
        boolean anonymous = false;
        while (named.getSimpleName().isEmpty() && named.getSuperclass() != null) {
            named = named.getSuperclass();
            anonymous = true;
        }
        List<String> parts = new ArrayList<>();
        for (Class<?> current = named; current != null && current != Object.class; current = current.getEnclosingClass()) {
            String simpleName = current.getSimpleName();
            if (!simpleName.isEmpty()) {
                parts.add(0, simpleName);
            }
        }
        String name = String.join("$", parts);
        return anonymous ? name + "$Anonymous" : name;
    }

    static ElementRef resolve(Screen screen, String path, String label, String labelKey) {
        if (path != null) {
            ElementRef ref = findByPath(screen, path);
            if (ref == null) {
                throw BridgeException.notFound(Protocol.ELEMENT_NOT_FOUND, "No element at path '" + path + "'");
            }
            return ref;
        }
        if (labelKey != null) {
            List<ElementRef> matches = findByLabelKey(screen, labelKey);
            if (matches.isEmpty()) {
                throw BridgeException.notFound(Protocol.ELEMENT_NOT_FOUND, "No element with labelKey '" + labelKey + "'");
            }
            if (matches.size() > 1) {
                List<String> paths = matches.stream().map(ElementRef::path).toList();
                throw BridgeException.unprocessable(Protocol.AMBIGUOUS_TARGET,
                        "labelKey '" + labelKey + "' matches " + matches.size() + " elements; use a path",
                        Map.of("matches", paths));
            }
            return matches.get(0);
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

    static ElementRef findByPath(Screen screen, String path) {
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
            List<? extends GuiEventListener> children = childElements(container);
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

    private static List<ElementRef> findByLabelKey(Screen screen, String expectedLabelKey) {
        List<ElementRef> matches = new ArrayList<>();
        collectByLabelKey(screen, "screen", expectedLabelKey, matches, Collections.newSetFromMap(new IdentityHashMap<>()), true);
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
                List<? extends GuiEventListener> children = childElements(container);
                for (int i = 0; i < children.size(); i++) {
                    collectByLabel(children.get(i), path + "/" + i, expectedLabel, matches, visiting, false);
                }
            } finally {
                visiting.remove(element);
            }
        }
    }

    private static void collectByLabelKey(
            GuiEventListener element,
            String path,
            String expectedLabelKey,
            List<ElementRef> matches,
            Set<GuiEventListener> visiting,
            boolean root
    ) {
        if (!root && expectedLabelKey.equals(labelKey(element))) {
            matches.add(ref(element, path));
        }
        if (element instanceof ContainerEventHandler container && visiting.add(element)) {
            try {
                List<? extends GuiEventListener> children = childElements(container);
                for (int i = 0; i < children.size(); i++) {
                    collectByLabelKey(children.get(i), path + "/" + i, expectedLabelKey, matches, visiting, false);
                }
            } finally {
                visiting.remove(element);
            }
        }
    }

    private static ElementRef ref(GuiEventListener element, String path) {
        return new ElementRef(path, element, typeName(element.getClass()), label(element));
    }
}
