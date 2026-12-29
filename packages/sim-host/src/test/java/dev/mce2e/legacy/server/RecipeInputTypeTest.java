package dev.mce2e.legacy.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

class RecipeInputTypeTest {
    private interface Sink<T> extends Consumer<T> {}
    private abstract static class Handler<K, V> implements Runnable, Sink<V> {}
    private abstract static class Specialized extends Handler<Number, Integer> {}
    private abstract static class Open<T extends Number> implements Consumer<T> {}
    private abstract static class Nested implements Consumer<List<String>> {}

    @Test
    void resolvesTheInputThroughSuperclassAndInterfaceBindings() {
        assertEquals(Integer.class, RecipeInputType.resolve(Specialized.class, Consumer.class, Number.class, Integer.class));
        assertNull(RecipeInputType.resolve(Specialized.class, Consumer.class, Number.class));
    }

    @Test
    void neitherUpperBoundsNorRawTypesProveAnInputContract() {
        assertNull(RecipeInputType.resolve(Open.class, Consumer.class, Number.class));
        assertNull(RecipeInputType.resolve(Consumer.class, Consumer.class, Object.class));
        assertNull(RecipeInputType.resolve(Nested.class, Consumer.class, List.class));
    }
}
