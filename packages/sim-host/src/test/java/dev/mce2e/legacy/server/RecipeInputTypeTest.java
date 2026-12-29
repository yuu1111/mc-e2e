package dev.mce2e.legacy.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

public class RecipeInputTypeTest {
    private interface Sink<T> extends Consumer<T> {}
    private abstract static class Handler<K, V> implements Runnable, Sink<V> {}
    private abstract static class Specialized extends Handler<Number, Integer> {}
    private abstract static class Open<T extends Number> implements Consumer<T> {}
    private abstract static class Nested implements Consumer<List<String>> {}
    public record Slots(String... items) {
        public Slots {
            if (items.length != 2) {
                throw new IllegalArgumentException("Two slots required");
            }
        }
    }
    static record Hidden(String[] items) {
        public Hidden {}
    }
    public static class NoArray {
        public NoArray() {}
        private NoArray(String[] items) {}
        public NoArray(Object[] items) {}
    }

    @Test
    void resolvesTheInputThroughSuperclassAndInterfaceBindings() {
        assertEquals(Integer.class, RecipeInputType.resolve(Specialized.class, Consumer.class, Number.class));
        assertNull(RecipeInputType.resolve(Specialized.class, Consumer.class, String.class));
    }

    @Test
    void neitherUpperBoundsNorRawTypesProveAnInputContract() {
        assertNull(RecipeInputType.resolve(Open.class, Consumer.class, Number.class));
        assertNull(RecipeInputType.resolve(Consumer.class, Consumer.class, Object.class));
        assertNull(RecipeInputType.resolve(Nested.class, Consumer.class, List.class));
    }

    @Test
    void passesTheWholeArrayAndRequiresTheConstructedSlotsToMatch() {
        String[] items = {"stone", "iron"};
        Slots slots = RecipeInputType.construct(Slots.class, items, input -> input.items().length == 2);
        assertEquals(List.of("stone", "iron"), List.of(slots.items()));
        assertNull(RecipeInputType.construct(Slots.class, items, input -> input.items()[0].equals("iron")));
        assertNull(RecipeInputType.construct(Slots.class, new String[]{"stone"}, input -> true));
    }

    @Test
    void requiresAPublicTypeAndAnExactPublicArrayConstructor() {
        String[] items = {"stone", "iron"};
        assertNull(RecipeInputType.construct(Hidden.class, items, input -> true));
        assertNull(RecipeInputType.construct(NoArray.class, items, input -> true));
    }
}
