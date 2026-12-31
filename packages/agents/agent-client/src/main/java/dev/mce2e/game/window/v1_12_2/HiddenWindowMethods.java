package dev.mce2e.game.window.v1_12_2;

import java.awt.Canvas;
import java.awt.Frame;
import org.lwjgl.opengl.Display;

class HiddenWindowMethods {
    public static boolean hidden() {
        // LWJGL 2 reports minimization, not the visibility of the parent window.
        Canvas parent = Display.getParent();
        return Display.isCreated() && !Display.isFullscreen() && parent != null && parent.isDisplayable()
                && !parent.isShowing() && parent.getParent() instanceof Frame frame && !frame.isVisible();
    }
}
