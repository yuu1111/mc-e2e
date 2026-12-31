package dev.mce2e.v26_4_1.client.ui;

import java.util.Map;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationTrigger;
import net.minecraft.client.gui.narration.ScreenNarrationCollector;

final class Accessibility {
    private Accessibility() {}

    static void append(AbstractWidget widget, Map<String, Object> entry) {
        if (widget == null) {
            return;
        }
        String narration;
        try {
            if (!widget.isVisible()) {
                return;
            }
            ScreenNarrationCollector collector = new ScreenNarrationCollector();
            collector.update(widget::updateNarration, NarrationTrigger.SYSTEM);
            narration = collector.collectNarrationText(true);
        } catch (RuntimeException ignored) {
            return;
        }
        if (!narration.isBlank()) {
            entry.put("narration", narration);
        }
    }
}
