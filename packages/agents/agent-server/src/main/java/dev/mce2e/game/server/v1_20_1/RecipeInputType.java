package dev.mce2e.game.server.v1_20_1;

import java.lang.reflect.Constructor;
import java.lang.reflect.MalformedParameterizedTypeException;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.lang.reflect.TypeVariable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

final class RecipeInputType {
    private RecipeInputType() {}

    static <C> Class<? extends C> resolve(Class<?> implementation, Class<?> contract, Class<C> base) {
        try {
            Class<?> input = resolve(implementation, contract, Map.of());
            return input != null && base.isAssignableFrom(input) ? input.asSubclass(base) : null;
        } catch (TypeNotPresentException | MalformedParameterizedTypeException | SecurityException | LinkageError e) {
            return null;
        }
    }

    static <C> C construct(Class<C> type, Object[] stacks, Predicate<C> valid) {
        try {
            int modifiers = type.getModifiers();
            if (!Modifier.isPublic(modifiers) || Modifier.isAbstract(modifiers)) {
                return null;
            }
            C input = construct(type, stacks);
            return input != null && valid.test(input) ? input : null;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return null;
        }
    }

    private static <C> C construct(Class<C> type, Object[] stacks) throws ReflectiveOperationException {
        Constructor<C> array;
        try {
            array = type.getConstructor(stacks.getClass());
        } catch (NoSuchMethodException absent) {
            Constructor<C> list = type.getConstructor(List.class);
            Type parameter = list.getGenericParameterTypes()[0];
            if (!(parameter instanceof ParameterizedType items) || items.getRawType() != List.class
                    || items.getActualTypeArguments()[0] != stacks.getClass().getComponentType()) {
                return null;
            }
            return list.newInstance(List.of(stacks));
        }
        return array.newInstance((Object) stacks);
    }

    private static Class<?> resolve(Type type, Class<?> contract, Map<TypeVariable<?>, Type> bindings) {
        Class<?> raw;
        if (type instanceof ParameterizedType parameterized) {
            raw = (Class<?>) parameterized.getRawType();
            Type[] arguments = parameterized.getActualTypeArguments();
            TypeVariable<?>[] variables = raw.getTypeParameters();
            Map<TypeVariable<?>, Type> resolved = new HashMap<>();
            for (int i = 0; i < arguments.length; i++) {
                Type argument = arguments[i];
                resolved.put(variables[i], argument instanceof TypeVariable<?> variable ? bindings.get(variable) : argument);
            }
            if (raw == contract) {
                return resolved.get(variables[0]) instanceof Class<?> input ? input : null;
            }
            bindings = resolved;
        } else if (type instanceof Class<?> parent) {
            raw = parent;
        } else {
            return null;
        }
        if (!contract.isAssignableFrom(raw)) {
            return null;
        }
        for (Type parent : raw.getGenericInterfaces()) {
            Class<?> input = resolve(parent, contract, bindings);
            if (input != null) {
                return input;
            }
        }
        return resolve(raw.getGenericSuperclass(), contract, bindings);
    }
}
