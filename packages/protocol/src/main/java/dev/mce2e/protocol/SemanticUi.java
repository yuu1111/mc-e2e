package dev.mce2e.protocol;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.WeakHashMap;
import java.util.function.Supplier;

public final class SemanticUi {
    private static final Map<Object, Supplier<Info>> providers = new WeakHashMap<>();
    private static final Map<Object, Supplier<List<Region>>> regions = new WeakHashMap<>();

    private SemanticUi() {}

    public record Info(String id, String role, String name, Map<String, ?> state, String value, boolean actionable) {
        public Info {
            if (id.isBlank() || role.isBlank() || name.isBlank()) {
                throw new IllegalArgumentException("Missing semantic identity");
            }
            state = Map.copyOf(state);
        }
    }

    public static synchronized void describe(Object element, Supplier<Info> provider) {
        providers.put(Objects.requireNonNull(element), Objects.requireNonNull(provider));
    }

    @FunctionalInterface
    public interface Action {
        String apply(String action, int amount, String target);
    }

    public record Region(Info info, int x, int y, int width, int height, Action handler) {
        public Region {
            Objects.requireNonNull(info);
            if (width <= 0 || height <= 0) {
                throw new IllegalArgumentException("Empty region");
            }
            if (info.actionable()) {
                Objects.requireNonNull(handler);
            }
        }
    }

    public static synchronized void virtual(Object screen, Supplier<List<Region>> provider) {
        regions.put(Objects.requireNonNull(screen), Objects.requireNonNull(provider));
    }

    public static List<Region> regions(Object screen) {
        Supplier<List<Region>> provider;
        synchronized (SemanticUi.class) {
            provider = regions.get(screen);
        }
        return provider == null ? List.of() : List.copyOf(provider.get());
    }

    public static synchronized void remove(Object element) {
        providers.remove(element);
        regions.remove(element);
    }

    public static Info read(Object element) {
        Supplier<Info> provider;
        synchronized (SemanticUi.class) {
            provider = providers.get(element);
        }
        return provider == null ? null : Objects.requireNonNull(provider.get());
    }
}
