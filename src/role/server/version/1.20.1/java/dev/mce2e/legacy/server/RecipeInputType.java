package dev.mce2e.legacy.server;

import java.lang.reflect.MalformedParameterizedTypeException;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.lang.reflect.TypeVariable;
import java.util.HashMap;
import java.util.Map;

final class RecipeInputType {
    private RecipeInputType() {}

    static Class<?> resolve(Class<?> implementation, Class<?> contract, Class<?>... supported) {
        try {
            Class<?> input = resolve(implementation, contract, Map.of());
            for (Class<?> candidate : supported) {
                if (candidate == input) {
                    return input;
                }
            }
            return null;
        } catch (TypeNotPresentException | MalformedParameterizedTypeException | LinkageError e) {
            return null;
        }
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
