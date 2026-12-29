package dev.mce2e.legacy.client;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import net.minecraft.client.gui.components.toasts.ToastComponent;

final class VisibleToasts {
    private static final Field VISIBLE = visibleField();

    private VisibleToasts() {}

    // @Accessor requires the exact array descriptor, but ToastInstance is private in 1.18.2.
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
        if (visible == null || !visible.trySetAccessible()) {
            throw new IllegalStateException("Cannot access visible toast array");
        }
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
