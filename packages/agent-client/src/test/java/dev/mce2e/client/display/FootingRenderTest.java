package dev.mce2e.client.display;

import static org.junit.jupiter.api.Assertions.assertFalse;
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
        assertTrue(generation.accepts(21));
    }

    @Test
    void aReusedSlotOrReplacedSectionCanAlreadyHaveValidGeometry() {
        var generation = new FootingRender.MeshGeneration();
        generation.select(1, true);
        generation.invalidate(20);
        generation.select(2, false);
        assertTrue(generation.accepts(10));
        generation.invalidate(30);
        generation.select(2, true);
        assertTrue(generation.accepts(10));
    }
}
