package dev.mce2e.v1_20_1.game.server;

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
        public Slots(List<String> items) {
            this("list", "constructor");
        }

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
        private NoArray(List<String> items) {}
    }
    public record ListSlots(List<String> items) {}
    public record RawSlots(List items) {}
    public record WildcardSlots(List<? extends String> items) {}
    public record GenericSlots<T extends String>(List<T> items) {}
    public record OtherSlots(List<Object> items) {}
    public record CollectionSlots(java.util.Collection<String> items) {}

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
    void prefersTheArrayAndNeverTriesTheListAfterFailure() {
        String[] items = {"stone", "iron"};
        Slots slots = RecipeInputType.construct(Slots.class, items, input -> input.items().length == 2);
        assertEquals(List.of("stone", "iron"), List.of(slots.items()));
        assertNull(RecipeInputType.construct(Slots.class, items, input -> input.items()[0].equals("list")));
        assertNull(RecipeInputType.construct(Slots.class, new String[]{"stone"}, input -> true));
    }

    @Test
    void passesAllSlotsInOrderToAnExactListConstructorAndValidatesTheResult() {
        String[] items = {"stone", "iron"};
        ListSlots slots = RecipeInputType.construct(ListSlots.class, items, input -> true);
        assertEquals(List.of("stone", "iron"), slots.items());
        assertNull(RecipeInputType.construct(ListSlots.class, items, input -> input.items().size() == 1));
    }

    @Test
    void rejectsUnprovenListElementsAndOtherCollectionTypes() {
        for (Class<?> type : List.of(RawSlots.class, WildcardSlots.class, GenericSlots.class,
                OtherSlots.class, CollectionSlots.class)) {
            assertNull(RecipeInputType.construct(type, new String[]{"stone"}, input -> true), type.getName());
        }
    }

    @Test
    void requiresAPublicTypeAndAnExactPublicConstructor() {
        String[] items = {"stone", "iron"};
        assertNull(RecipeInputType.construct(Hidden.class, items, input -> true));
        assertNull(RecipeInputType.construct(NoArray.class, items, input -> true));
    }
}
