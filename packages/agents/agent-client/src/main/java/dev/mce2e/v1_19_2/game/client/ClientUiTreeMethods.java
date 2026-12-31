package dev.mce2e.v1_19_2.game.client;

class ClientUiTreeMethods {
    static Bounds bounds(GuiEventListener element) {
        if (element instanceof AbstractWidget widget) {
            return new Bounds(widget.x, widget.y, widget.getWidth(), widget.getHeight());
        }
        return new Bounds(0, 0, 0, 0);
    }

    private static boolean focused(GuiEventListener element) {
        return element instanceof AbstractWidget widget ? widget.isFocused()
                : element instanceof ContainerEventHandler container && container.getFocused() != null;
    }
}
