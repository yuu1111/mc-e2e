package dev.mce2e.game.server.v1_21_1_game;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.mce2e.protocol.Api;
import dev.mce2e.protocol.Protocol;
import dev.mce2e.protocol.http.BridgeException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.nbt.CollectionTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.EndTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

final class NbtProjection {
    private static final String BYTES = "maxBytes";
    private static final String DEPTH = "maxDepth";
    private static final String NODES = "maxNodes";
    private static final String CYCLE = "cycle";
    private static final int RESERVED = new GsonBuilder().disableHtmlEscaping().create()
            .toJson(new Api.Success(true, response(Map.of(), List.of(BYTES, DEPTH, NODES, CYCLE))))
            .getBytes(StandardCharsets.UTF_8).length;

    private final Set<Tag> active = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Set<String> reasons = new LinkedHashSet<>();
    private final int maxDepth;
    private int nodes;
    private int bytes;
    private Map<String, Object> projected;

    NbtProjection(JsonObject request) {
        bytes = limit(request, BYTES, 4194304, 256, 67108864) - RESERVED - 8;
        maxDepth = limit(request, DEPTH, 64, 1, 256);
        nodes = limit(request, NODES, 100000, 1, 1000000);
    }

    private static int limit(JsonObject request, String key, int fallback, int min, int max) {
        if (!request.has(key)) {
            return fallback;
        }
        JsonElement value = request.get(key);
        if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber()) {
            try {
                int n = value.getAsBigDecimal().intValueExact();
                if (n >= min && n <= max) {
                    return n;
                }
            } catch (ArithmeticException | NumberFormatException ignored) {
            }
        }
        throw BridgeException.badRequest(Protocol.INVALID_REQUEST, key + " must be an integer in " + min + ".." + max);
    }

    Map<String, Object> project(CompoundTag root) {
        projected = new LinkedHashMap<>();
        active.add(root);
        compound(root, projected, 0);
        active.remove(root);
        return projected;
    }

    Map<String, Object> projectJson(JsonObject root) {
        projected = new LinkedHashMap<>();
        jsonObject(root, projected, 0);
        return projected;
    }

    private void jsonObject(JsonObject object, Map<String, Object> output, int depth) {
        for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
            if (!visit(depth) || !key(entry.getKey(), output.isEmpty())) {
                break;
            }
            Object value = jsonValue(entry.getValue(), depth + 1);
            if (value != null) {
                output.put(entry.getKey(), value);
            }
        }
    }

    private Object jsonValue(JsonElement element, int depth) {
        if (element.isJsonNull()) {
            return spend(4) ? element : null;
        }
        if (element.isJsonPrimitive()) {
            JsonPrimitive primitive = element.getAsJsonPrimitive();
            if (primitive.isBoolean()) {
                return scalar(primitive.getAsBoolean());
            }
            return primitive.isNumber() ? scalar(primitive.getAsNumber()) : scalar(primitive.getAsString());
        }
        if (!spend(2)) {
            return null;
        }
        if (element.isJsonObject()) {
            LinkedHashMap<String, Object> child = new LinkedHashMap<String, Object>();
            jsonObject(element.getAsJsonObject(), child, depth);
            return child;
        }
        ArrayList<Object> list = new ArrayList<>();
        for (JsonElement item : element.getAsJsonArray()) {
            if (!visit(depth) || (!list.isEmpty() && !spend(1))) {
                break;
            }
            Object value = jsonValue(item, depth + 1);
            if (value == null && !spend(4)) {
                break;
            }
            list.add(value);
        }
        return list;
    }

    Map<String, ?> inspection(CompoundTag root) {
        bytes -= ",\"source\":\"nbt\"".length();
        LinkedHashMap<String, Object> result = new LinkedHashMap<String, Object>(success(project(root)));
        result.put("source", "nbt");
        return result;
    }

    Map<String, ?> success(Map<String, ?> state) {
        if (state == projected) {
            return response(state, List.copyOf(reasons));
        }
        LinkedHashMap<String, Object> output = new LinkedHashMap<String, Object>();
        if (projected != null && state.get("nbt") == projected) {
            output.put("nbt", projected);
        }
        for (Map.Entry<String, ?> entry : state.entrySet()) {
            if (entry.getValue() == projected) {
                continue;
            }
            if (!key(entry.getKey(), output.isEmpty())) {
                break;
            }
            Object value = scalar(entry.getValue());
            if (value == null) {
                break;
            }
            output.put(entry.getKey(), value);
        }
        return response(output, List.copyOf(reasons));
    }

    private static Map<String, ?> response(Map<String, ?> state, List<String> reasons) {
        return Map.of("success", true, "state", state, "truncated", !reasons.isEmpty(), "truncationReasons", reasons);
    }

    private void compound(CompoundTag tag, Map<String, Object> output, int depth) {
        for (String name : tag.getAllKeys()) {
            if (!visit(depth) || !key(name, output.isEmpty())) {
                break;
            }
            Object value = value(tag.get(name), depth + 1);
            if (value != null) {
                output.put(name, value);
            }
        }
    }

    private boolean visit(int depth) {
        if (reasons.contains(BYTES)) {
            return false;
        }
        if (nodes == 0) {
            reasons.add(NODES);
            return false;
        }
        if (depth >= maxDepth) {
            reasons.add(DEPTH);
            return false;
        }
        nodes--;
        return true;
    }

    private Object value(Tag tag, int depth) {
        if (tag instanceof NumericTag numeric) {
            return scalar(number(numeric));
        }
        if (tag instanceof StringTag text) {
            return scalar(text.getAsString());
        }
        if (tag instanceof EndTag) {
            return scalar("END");
        }
        if (!active.add(tag)) {
            reasons.add(CYCLE);
            return null;
        }
        try {
            if (!spend(2)) {
                return null;
            }
            if (tag instanceof CompoundTag child) {
                LinkedHashMap<String, Object> result = new LinkedHashMap<String, Object>();
                compound(child, result, depth);
                return result;
            }
            int length = size(tag);
            ArrayList<Object> values = new ArrayList<>();
            for (int i = 0; i < length; i++) {
                if (!visit(depth) || (i > 0 && !spend(1))) {
                    break;
                }
                Object next = value(element(tag, i), depth + 1);
                if (next == null && !spend(4)) {
                    break;
                }
                values.add(next);
            }
            return values;
        } finally {
            active.remove(tag);
        }
    }

    private boolean key(String name, boolean first) {
        return spend(first ? 1 : 2) && quoted(name);
    }

    private Object scalar(Object value) {
        if (value instanceof Number number && !Double.isFinite(number.doubleValue())) {
            value = number.toString();
        }
        boolean fits = value instanceof String text ? quoted(text) : spend(value.toString().length());
        return fits ? value : null;
    }

    private boolean quoted(String text) {
        if (!spend(2)) {
            return false;
        }
        for (int i = 0; i < text.length();) {
            int c = text.codePointAt(i);
            i += Character.charCount(c);
            int width = switch (c) {
                case '"', '\\', '\t', '\b', '\n', '\r', '\f' -> 2;
                case 0x2028, 0x2029 -> 6;
                default -> c < 32 ? 6 : c < 128 ? 1 : c < 2048 ? 2 : c < 65536 ? 3 : 4;
            };
            if (!spend(width)) {
                return false;
            }
        }
        return true;
    }

    private boolean spend(int size) {
        if (size > bytes) {
            reasons.add(BYTES);
            return false;
        }
        bytes -= size;
        return true;
    }

    private static Number number(NumericTag value) {
        return value.getAsNumber();
    }

    private static int size(Tag tag) {
        return ((CollectionTag<?>) tag).size();
    }

    private static Tag element(Tag tag, int index) {
        return ((CollectionTag<?>) tag).get(index);
    }
}
