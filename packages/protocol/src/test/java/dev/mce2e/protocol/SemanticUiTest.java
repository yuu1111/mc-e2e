package dev.mce2e.protocol;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class SemanticUiTest {
    @Test
    void virtualStateIsLiveAndScopedToOneScreen() {
        Object screen = new Object();
        AtomicInteger value = new AtomicInteger();
        SemanticUi.virtual(screen, () -> List.of(new SemanticUi.Region(
                new SemanticUi.Info("range", "slider", "Range", Map.of("n", value.get()), "", true),
                1, 1, 40, 12, (op, n, target) -> {
                    if (n < 0) return "out_of_range";
                    value.set(n);
                    return null;
                })));
        var action = SemanticUi.regions(screen).getFirst().handler();
        assertNull(action.apply("set", 4, ""));
        assertEquals("out_of_range", action.apply("set", -1, ""));
        assertEquals(4, SemanticUi.regions(screen).getFirst().info().state().get("n"));
        assertTrue(SemanticUi.regions(new Object()).isEmpty());
        SemanticUi.remove(screen);
        assertTrue(SemanticUi.regions(screen).isEmpty());
    }
}
