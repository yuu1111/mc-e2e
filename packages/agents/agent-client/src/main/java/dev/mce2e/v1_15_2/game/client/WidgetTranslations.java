package dev.mce2e.v1_15_2.game.client;

import com.google.common.collect.MapMaker;
import java.util.Map;

public final class WidgetTranslations {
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
