package dev.mce2e.client;

import java.util.Map;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationTrigger;
import net.minecraft.client.gui.narration.ScreenNarrationCollector;

final class Accessibility {
    private Accessibility() {}

    static void append(AbstractWidget widget, Map<String, Object> entry) {
        if (widget == null) return;
        String narration;
        try {
            if (!widget.isVisible()) return;
            var collector = new ScreenNarrationCollector();
            collector.update(widget::updateNarration, NarrationTrigger.SYSTEM);
            narration = collector.collectNarrationText(true);
        } catch (RuntimeException ignored) {
            // A failed mod callback must not hide unrelated controls from the snapshot.
            return;
        }
        if (!narration.isBlank()) entry.put("narration", narration);
    }
}
