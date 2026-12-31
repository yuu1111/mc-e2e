package dev.mce2e.v26_4_1.client.ui;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.FluidState;
import org.joml.Matrix3x2fc;
import org.joml.Vector2f;

public final class RenderCapture {
    private static final MethodHandle SCISSOR = scissorHandle();

    private static MethodHandle scissorHandle() {
        try {
            Field field = GuiGraphicsExtractor.class.getDeclaredField("scissorStack");
            MethodHandles.Lookup lookup = MethodHandles.lookup();
            MethodHandle stack = MethodHandles.privateLookupIn(GuiGraphicsExtractor.class, lookup).unreflectGetter(field);
            MethodHandle peek = MethodHandles.privateLookupIn(field.getType(), lookup)
                    .findVirtual(field.getType(), "peek", MethodType.methodType(ScreenRectangle.class));
            return MethodHandles.filterReturnValue(stack, peek);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private static ScreenRectangle clip(GuiGraphicsExtractor graphics) {
        try {
            return (ScreenRectangle) SCISSOR.invokeExact(graphics);
        } catch (Throwable cause) {
            throw new IllegalStateException("Cannot read GUI clip", cause);
        }
    }

    private static Screen owner;
    private static final List<Map<String, Object>> lines = new ArrayList<>();
    private static final DrawCommands draws = new DrawCommands();
    private static boolean collecting;
    private static Thread captureThread;
    private static int tooltipDepth;

    private RenderCapture() {}

    public static List<Map<String, Object>> elements(Screen screen) {
        if (screen == null || screen != owner || collecting) {
            return List.of();
        }
        ArrayList<Map<String, Object>> result = new ArrayList<>(lines);
        result.addAll(draws.elements());
        return result;
    }

    static boolean drawTruncated(Screen screen) {
        return screen != null && screen == owner && !collecting && draws.truncated();
    }

    public static void sprite(Identifier id) {
        if (collecting) {
            draws.sprite(id);
        }
    }

    public static void fluid(FluidState state, FluidModel model) {
        if (Thread.currentThread() == captureThread && collecting && !state.isEmpty()) {
            draws.fluid(BuiltInRegistries.FLUID.getKey(state.getType()), model.stillMaterial().sprite().contents().name());
        }
    }

    public static void picture(PictureInPictureRenderState state) {
        if (collecting) {
            draws.picture(state.getClass().getName(), state.bounds());
        }
    }

    public static void draw(GuiElementRenderState state) {
        if (collecting) {
            draws.add(state);
        }
    }

    public static void item(GuiGraphicsExtractor graphics, ItemStack stack, int x, int y) {
        if (!collecting || stack.isEmpty()) {
            return;
        }
        draws.item(BuiltInRegistries.ITEM.getKey(stack.getItem()), stack.getCount(), x, y,
                graphics.pose(), clip(graphics));
    }

    public static void edit(GuiGraphicsExtractor graphics, EditBox field) {
        if (!collecting) {
            return;
        }
        draws.edit(field.getClass().getSimpleName(), field.isFocused(), field.getRectangle(),
                graphics.pose(), clip(graphics));
    }

    public static void begin(Screen screen) {
        captureThread = Thread.currentThread();
        owner = screen;
        lines.clear();
        tooltipDepth = 0;
        collecting = screen != null;
        if (collecting) {
            draws.begin(screen.width, screen.height);
        }
    }

    public static void end() {
        collecting = false;
        captureThread = null;
    }

    public static void tooltip(boolean entering) {
        if (collecting) {
            tooltipDepth += entering ? 1 : -1;
        }
    }

    public static void capture(FormattedCharSequence text, Matrix3x2fc pose, int x, int y, ScreenRectangle bounds) {
        if (!collecting || bounds == null || bounds.right() <= 0 || bounds.bottom() <= 0
                || bounds.left() >= owner.width || bounds.top() >= owner.height) {
            return;
        }
        StringBuilder value = new StringBuilder();
        text.accept((index, style, codePoint) -> {
            value.appendCodePoint(codePoint);
            return true;
        });
        if (value.isEmpty()) {
            return;
        }
        Vector2f origin = pose.transformPosition(x, y, new Vector2f());
        lines.add(Map.of("kind", tooltipDepth > 0 ? "tooltip" : "text", "text", value.toString(),
                "x", Math.round(origin.x), "y", Math.round(origin.y), "source", "inferred"));
    }
}
