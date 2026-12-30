package dev.mce2e.game.client.v1_15_2;

import com.google.common.collect.MapMaker;
import java.util.Map;

public final class WidgetTranslations {
    // Equal translations may come from different keys, so a value-based reverse lookup is ambiguous.
    private static final Map<String, String> KEYS = new MapMaker().weakKeys().makeMap();

    private WidgetTranslations() {}

    public static void remember(String message, String key) {
        if (message != key) {
            KEYS.put(message, key);
        }
    }

    static String key(String message) {
        return KEYS.get(message);
    }
}
