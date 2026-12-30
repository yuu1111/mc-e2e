package dev.mce2e.client.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

class AccessibilityTest {
    private static AbstractWidget widget(Consumer<NarrationElementOutput> narration) {
        return new AbstractWidget(0, 0, 16, 16, Component.empty()) {
            @Override
            protected void extractWidgetRenderState(GuiGraphicsExtractor graphics) {}

            @Override
            protected void updateWidgetNarration(NarrationElementOutput output) {
                narration.accept(output);
            }
        };
    }

    @Test
    void anIconWithoutALabelKeepsItsNarrationAcrossReads() {
        var icon = widget(output -> output.add(NarratedElementType.TITLE, Component.literal("Next page")));
        for (int read = 0; read < 2; read++) {
            var entry = new HashMap<String, Object>();
            Accessibility.append(icon, entry);
            assertEquals("Next page", entry.get("narration"));
        }
    }

    @Test
    void blankHiddenAndFailedNarrationsLeaveTheElementIntact() {
        var entry = new HashMap<String, Object>();
        entry.put("label", "Settings");
        var hidden = widget(output -> output.add(NarratedElementType.TITLE, "Hidden"));
        hidden.setVisible(false);
        Accessibility.append(hidden, entry);
        Accessibility.append(widget(output -> output.add(NarratedElementType.TITLE, " ")), entry);
        Accessibility.append(widget(output -> {
            output.add(NarratedElementType.TITLE, "Partial");
            throw new IllegalStateException("Widget not ready");
        }), entry);
        assertEquals(Map.of("label", "Settings"), entry);
    }
}
