package dev.mce2e.game.client.v1_18_2_toasts;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import net.minecraft.client.gui.components.toasts.ToastComponent;

final class VisibleToasts {
    private static final Field VISIBLE = visibleField();

    private VisibleToasts() {}

    private static Field visibleField() {
        Field visible = null;
        for (Field field : ToastComponent.class.getDeclaredFields()) {
            Class<?> type = field.getType();
            if (!Modifier.isStatic(field.getModifiers()) && Modifier.isFinal(field.getModifiers())
                    && type.isArray() && type.getComponentType().getEnclosingClass() == ToastComponent.class) {
                if (visible != null) {
                    throw new IllegalStateException("Ambiguous visible toast array");
                }
                visible = field;
            }
        }
        if (visible == null) {
            throw new IllegalStateException("Cannot access visible toast array");
        }
        visible.setAccessible(true);
        return visible;
    }

    static boolean empty(ToastComponent toasts) {
        try {
            for (Object toast : (Object[]) VISIBLE.get(toasts)) {
                if (toast != null) {
                    return false;
                }
            }
            return true;
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }
}
