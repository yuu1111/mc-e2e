package dev.mce2e.game.client.v1_11_2;

import dev.mce2e.game.client.mixin.GuiLabelAccess;
import net.minecraft.client.gui.GuiLabel;

class ClientUiTreeMethods {
    static Bounds bounds(GuiEventListener element) {
        if (element instanceof GuiLabel label) {
            GuiLabelAccess size = (GuiLabelAccess) label;
            return new Bounds(label.x, label.y, size.mce2e$width(), size.mce2e$height());
        }
        if (element instanceof AbstractWidget button) {
            return new Bounds(button.xPosition, button.yPosition, button.getButtonWidth(), ((WidgetAccess) button).mce2e$height());
        }
        if (element instanceof EditBox box) {
            EditAccess size = (EditAccess) box;
            return new Bounds(box.xPosition, box.yPosition, size.mce2e$width(), size.mce2e$height());
        }
        return new Bounds(0, 0, 0, 0);
    }
}
