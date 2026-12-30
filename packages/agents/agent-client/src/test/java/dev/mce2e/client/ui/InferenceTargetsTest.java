package dev.mce2e.client.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class InferenceTargetsTest {
    private static final Map<String, Object> LABEL = Map.of("text", "Options");
    private static final Map<String, Object> BUTTON = Map.of("text", "Options", "kind", "button", "x", 99, "y", 0);

    @Test
    void renderedCopiesOfAControlDoNotBlockPointerActionsButStillMatchReads() {
        List<Map<String, Object>> elements = List.of(BUTTON, Map.of("text", "Options", "kind", "text"),
                Map.of("text", "Options", "kind", "tooltip"));
        assertEquals(List.of(BUTTON), InferredUi.candidates(elements, LABEL, "click", 100, 100));
        assertEquals(List.of(BUTTON), InferredUi.candidates(elements, LABEL, "hover", 100, 100));
        assertEquals(elements, InferredUi.candidates(elements, LABEL, "read", 100, 100));
    }

    @Test
    void hoverCanReachDisabledControlsAndMultipleValidTargetsStayAmbiguous() {
        Map<String, Object> disabled = Map.of("text", "Options", "enabled", false, "x", 2, "y", 3);
        List<Map<String, Object>> elements = List.of(disabled, BUTTON,
                Map.of("text", "Options", "visible", false), Map.of("text", "Options", "width", 0),
                Map.of("text", "Options", "x", 99, "y", 4, "width", 2));
        assertEquals(List.of(BUTTON), InferredUi.candidates(elements, LABEL, "click", 100, 100));
        assertEquals(List.of(disabled, BUTTON), InferredUi.candidates(elements, LABEL, "hover", 100, 100));
    }

    @Test
    void aDisabledSemanticTargetCannotBeBypassedViaAnInferredButton() {
        Map<String, Object> locked = Map.of("source", "explicit", "id", "locked", "text", "Options", "actionable", false);
        assertEquals(List.of(locked), InferredUi.candidates(List.of(BUTTON, locked), LABEL, "click", 100, 100));
        Map<String, Object> active = Map.of("source", "explicit", "id", "active", "text", "Options", "actionable", true);
        assertEquals(List.of(active), InferredUi.candidates(List.of(BUTTON, locked, active), LABEL, "click", 100, 100));
    }
}
