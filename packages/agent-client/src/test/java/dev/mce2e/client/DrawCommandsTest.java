package dev.mce2e.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.state.gui.BlitRenderState;
import net.minecraft.client.renderer.state.gui.ColoredRectangleRenderState;
import net.minecraft.client.renderer.state.gui.TiledBlitRenderState;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2f;
import org.junit.jupiter.api.Test;

class DrawCommandsTest {
    private final DrawCommands frame = new DrawCommands();

    @Test
    void transformedRectanglesIntersectScissorAndScreenBeforeIndexing() {
        frame.begin(100, 50);
        var scissor = new ScreenRectangle(20, 10, 200, 100);
        var pose = new Matrix3x2f().translation(15, 12);
        frame.add(new ColoredRectangleRenderState(null, null, pose, 0, 0, 2, 2, -1, -1, scissor));
        frame.add(new ColoredRectangleRenderState(null, null, pose, 110, 70, 0, 0, -1, -2, scissor));
        assertEquals(Map.of("source", "inferred", "kind", "rect", "path", "draw/0", "x", 20, "y", 12,
                "width", 80, "height", 38, "color", -1, "color2", -2), frame.elements().getFirst());
    }

    @Test
    void spriteTakesPrecedenceOverAtlasAndCannotLeakThroughAClippedCommand() {
        frame.begin(100, 50);
        var pose = new Matrix3x2f();
        frame.sprite(Identifier.parse("test:knob"));
        frame.sprite(Identifier.parse("test:atlas"));
        frame.add(new TiledBlitRenderState(null, null, pose, 4, 8, 2, 3, 24, 18, 0, .5f, 0, 1, -1, null));
        var tile = frame.elements().getFirst();
        assertEquals("test:knob", tile.get("sprite"));
        assertEquals(4, tile.get("tileWidth"));
        assertEquals(.5f, tile.get("u1"));
        frame.sprite(Identifier.parse("test:hidden"));
        frame.add(new BlitRenderState(null, null, pose, -20, 0, -5, 10, 0, 1, 0, 1, -1, null));
        frame.add(new BlitRenderState(null, null, pose, 0, 0, 5, 10, 0, 1, 0, 1, -1, null));
        assertEquals(2, frame.elements().size());
        assertFalse(frame.elements().getLast().containsKey("sprite"));
    }

    @Test
    void overflowOnlyAffectsTheCurrentFrameAndNeverReusesItsIdentifiers() {
        frame.begin(100, 50);
        var blit = new BlitRenderState(null, null, new Matrix3x2f(), 0, 0, 20, 10, 0, 1, 0, 1, -1, null);
        for (int i = 0; i < 512; i++) frame.add(blit);
        assertFalse(frame.truncated());
        frame.add(blit);
        assertTrue(frame.truncated());
        var snapshot = frame.elements();
        frame.sprite(Identifier.parse("test:old"));
        frame.begin(12, 12);
        frame.add(blit);
        assertFalse(frame.truncated());
        assertEquals(512, snapshot.size());
        assertEquals(1, frame.elements().size());
        assertEquals(12, frame.elements().getFirst().get("width"));
        assertFalse(frame.elements().getFirst().containsKey("sprite"));
    }
}
