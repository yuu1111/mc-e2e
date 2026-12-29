package dev.mce2e.legacy.client;

import net.minecraft.network.chat.TextComponent;
import net.minecraft.network.chat.TranslatableComponent;

class ClientUiTree {
    private static String translationKey(Component component) {
        return component instanceof TranslatableComponent translatable ? translatable.getKey() : null;
    }

    private static String contentType(Component component) {
        if (component instanceof TranslatableComponent) {
            return "translatable";
        }
        return component instanceof TextComponent ? "literal" : "other";
    }
}
