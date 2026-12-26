package dev.mce2e.protocol;

import java.util.Map;
import java.util.Objects;
import java.util.WeakHashMap;
import java.util.function.Supplier;

public final class SemanticUi {
    private static final Map<Object, Supplier<Info>> providers = new WeakHashMap<>();

    private SemanticUi() {}

    public record Info(String id, String role, String name, Map<String, ?> state, String value, boolean actionable) {
        public Info {
            if (id.isBlank() || role.isBlank() || name.isBlank()) throw new IllegalArgumentException("Missing semantic identity");
            state = Map.copyOf(state);
        }
    }

    public static synchronized void describe(Object element, Supplier<Info> provider) {
        providers.put(Objects.requireNonNull(element), Objects.requireNonNull(provider));
    }

    public static synchronized void remove(Object element) {
        providers.remove(element);
    }

    public static Info read(Object element) {
        Supplier<Info> provider;
        synchronized (SemanticUi.class) {
            provider = providers.get(element);
        }
        return provider == null ? null : Objects.requireNonNull(provider.get());
    }
}
