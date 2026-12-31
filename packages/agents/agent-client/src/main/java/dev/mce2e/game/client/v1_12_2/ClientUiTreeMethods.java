package dev.mce2e.game.client.v1_12_2;

import dev.mce2e.game.client.mixin.GuiLabelAccess;
import net.minecraft.client.gui.GuiLabel;

class ClientUiTreeMethods {
    private static boolean focused(GuiEventListener element) {
        if (element instanceof EditBox box) {
            return box.isFocused();
        }
        return element instanceof Screen screen && TextFields.fields(screen).stream().anyMatch(EditBox::isFocused);
    }

    private static List<? extends GuiEventListener> childElements(ContainerEventHandler container) {
        ChildrenAccess children = (ChildrenAccess) container;
        List<GuiEventListener> result = new ArrayList<>(children.mce2e$buttons());
        result.addAll(children.mce2e$labels());
        result.addAll(TextFields.fields(container));
        return result;
    }

    static Bounds bounds(GuiEventListener element) {
        if (element instanceof GuiLabel label) {
            GuiLabelAccess size = (GuiLabelAccess) label;
            return new Bounds(label.x, label.y, size.mce2e$width(), size.mce2e$height());
        }
        if (element instanceof AbstractWidget button) {
            return new Bounds(button.x, button.y, button.getButtonWidth(), ((WidgetAccess) button).mce2e$height());
        }
        if (element instanceof EditBox box) {
            EditAccess size = (EditAccess) box;
            return new Bounds(box.x, box.y, size.mce2e$width(), size.mce2e$height());
        }
        return new Bounds(0, 0, 0, 0);
    }

    private static boolean visible(GuiEventListener element) {
        if (element instanceof GuiLabel label) {
            return label.visible;
        }
        return element instanceof EditBox box ? box.getVisible()
                : !(element instanceof AbstractWidget button) || button.visible;
    }

    static boolean interactive(GuiEventListener element) {
        return !(element instanceof GuiLabel) && enabled(element);
    }

    private static String label(GuiEventListener element) {
        if (element instanceof GuiLabel label) {
            return String.join("\n", ((GuiLabelAccess) label).mce2e$lines());
        }
        Component text = component(element);
        return text == null ? null : text.getUnformattedText();
    }
}
