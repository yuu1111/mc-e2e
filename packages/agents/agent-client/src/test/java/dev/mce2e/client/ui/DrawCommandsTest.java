package dev.mce2e.client.ui;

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
    void sharedTiledIconOnlyIdentifiesTheImmediatelyAssociatedFluid() {
        frame.begin(64, 32);
        var id = Identifier.parse("test:liquid");
        var sprite = Identifier.parse("test:mek_liquid/liquid");
        var tile = new TiledBlitRenderState(null, null, new Matrix3x2f(), 16, 16, 0, 0, 16, 16, 0, 1, 0, 1, -1, null);
        frame.fluid(id, sprite);
        frame.sprite(sprite);
        frame.add(tile);
        var fluid = frame.elements().getFirst();
        assertEquals("fluid", fluid.get("material"));
        assertEquals("test:liquid", fluid.get("fluid"));
        frame.sprite(sprite);
        frame.add(tile);
        var chemical = frame.elements().getLast();
        assertEquals("chemical", chemical.get("material"));
        assertFalse(chemical.containsKey("fluid"));
        frame.fluid(id, sprite);
        frame.sprite(Identifier.parse("test:gas/steam"));
        frame.add(tile);
        assertEquals("gas", frame.elements().getLast().get("material"));
        frame.sprite(Identifier.parse("test:panel"));
        frame.add(tile);
        assertFalse(frame.elements().getLast().containsKey("material"));
    }

    @Test
    void customPicturesAreClippedAndCountedOnceWithoutInventingAnItemId() {
        frame.begin(30, 30);
        frame.picture("test.Hidden", new ScreenRectangle(31, 31, 8, 8));
        frame.picture("test.Preview", new ScreenRectangle(22, 12, 16, 16));
        assertEquals(1, frame.elements().size());
        assertEquals(Map.of("source", "inferred", "kind", "gpu", "path", "draw/0", "type", "test.Preview",
                "x", 22, "y", 12, "width", 8, "height", 16), frame.elements().getFirst());
    }

    @Test
    void itemsAndEditFieldsUseScreenCoordinatesAndOnlyIndexVisibleContent() {
        frame.begin(48, 40);
        var pose = new Matrix3x2f().translation(10, 4).scale(2);
        var scissor = new ScreenRectangle(18, 10, 60, 50);
        var id = Identifier.parse("minecraft:diamond_pickaxe");
        frame.item(id, 0, 5, 5, pose, scissor);
        frame.item(id, 1, -20, 0, pose, scissor);
        frame.item(id, 3, 4, 2, pose, scissor);
        frame.edit("SearchField", true, new ScreenRectangle(1, 11, 30, 9), pose, scissor);
        assertEquals(2, frame.elements().size());
        assertEquals(Map.of("source", "inferred", "kind", "item", "path", "draw/0",
                "x", 18, "y", 10, "width", 30, "height", 30, "item", id.toString(), "count", 3),
                frame.elements().getFirst());
        assertEquals(Map.of("source", "inferred", "kind", "edit", "path", "draw/1",
                "x", 18, "y", 26, "width", 30, "height", 14, "type", "SearchField", "focused", true),
                frame.elements().getLast());
    }

    @Test
    void decorationBetweenContiguousCellsDoesNotRestartNumberingOrAttachToAnItem() {
        frame.begin(120, 50);
        var pose = new Matrix3x2f();
        for (int x : new int[]{0, 18, 72}) {
            frame.sprite(Identifier.parse("test:slot"));
            frame.add(new BlitRenderState(null, null, pose, x, 0, x + 18, 18, 0, 1, 0, 1, -1, null));
            frame.item(Identifier.parse("test:rod"), 1, x + 1, 1, pose, null);
            assertEquals(x == 18 ? 1 : 0, frame.elements().getLast().get("cell"));
            frame.add(new ColoredRectangleRenderState(null, null, pose, x, 0, x + 18, 18, -1, -1, null));
            frame.item(Identifier.parse("test:rod"), 1, x + 1, 1, pose, null);
            assertFalse(frame.elements().getLast().containsKey("background"));
        }
    }

    @Test
    void emptyCellsCountButNearbyItemsAreNotRecipeContents() {
        frame.begin(100, 50);
        var pose = new Matrix3x2f();
        for (int x : new int[]{0, 18}) {
            frame.sprite(Identifier.parse("test:slot"));
            frame.add(new BlitRenderState(null, null, pose, x, 0, x + 18, 18, 0, 1, 0, 1, -1, null));
        }
        var item = Identifier.parse("test:rod");
        frame.item(item, 1, 19, 1, pose, null);
        assertEquals("test:slot", frame.elements().getLast().get("background"));
        assertEquals(1, frame.elements().getLast().get("cell"));
        frame.item(item, 1, 35, 1, pose, null);
        assertFalse(frame.elements().getLast().containsKey("background"));
    }

    @Test
    void overflowOnlyAffectsTheCurrentFrameAndNeverReusesItsIdentifiers() {
        frame.begin(100, 50);
        var blit = new BlitRenderState(null, null, new Matrix3x2f(), 0, 0, 20, 10, 0, 1, 0, 1, -1, null);
        for (int i = 0; i < DrawCommands.LIMIT; i++) frame.add(blit);
        assertFalse(frame.truncated());
        frame.add(blit);
        assertTrue(frame.truncated());
        var snapshot = frame.elements();
        frame.sprite(Identifier.parse("test:old"));
        frame.begin(12, 12);
        frame.add(blit);
        assertFalse(frame.truncated());
        assertEquals(DrawCommands.LIMIT, snapshot.size());
        assertEquals(1, frame.elements().size());
        assertEquals(12, frame.elements().getFirst().get("width"));
        assertFalse(frame.elements().getFirst().containsKey("sprite"));
    }
}
