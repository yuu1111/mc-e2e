package dev.mce2e.client.display;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class FootingRenderTest {
    @Test
    void lateUploadOfSupersededMeshDoesNotSatisfyTheLatestUpdate() {
        var generation = new FootingRender.MeshGeneration();
        generation.select(1, true);
        generation.invalidate(10);
        generation.invalidate(20);
        generation.select(1, false);
        assertFalse(generation.accepts(15));
        var stale = generation.snapshot();
        assertEquals("staleMesh", stale.reason());
        assertFalse(stale.rendered());
        assertEquals(1L, stale.sectionNode());
        assertEquals(3L, stale.generation());
        assertEquals(20L, stale.updateNanos());
        assertEquals(15L, stale.compileStartNanos());
        assertTrue(generation.accepts(20));
        assertEquals(20L, generation.snapshot().compileStartNanos());
        assertTrue(generation.accepts(21));
        generation.beginFrame();
        assertEquals("noOpaquePass", generation.snapshot().reason());
        assertNull(generation.snapshot().sectionNode());
        assertNull(generation.snapshot().compileStartNanos());
    }

    @Test
    void aReusedSlotOrReplacedSectionCanAlreadyHaveValidGeometry() {
        var generation = new FootingRender.MeshGeneration();
        generation.select(1, true);
        generation.invalidate(20);
        generation.select(2, false);
        assertNull(generation.snapshot().updateNanos());
        assertTrue(generation.accepts(10));
        generation.invalidate(30);
        assertEquals("sectionUpdate", generation.snapshot().reason());
        assertNull(generation.snapshot().compileStartNanos());
        generation.select(2, true);
        assertNull(generation.snapshot().updateNanos());
        assertTrue(generation.accepts(10));
    }
}
