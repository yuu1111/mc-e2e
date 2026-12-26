package dev.mce2e.server;

import com.google.gson.JsonElement;
import dev.mce2e.protocol.BridgeException;
import dev.mce2e.protocol.Protocol;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;

final class NbtProjection {
    private static final Set<String> STANDARD = Set.of(
            "id", "x", "y", "z", "slot", "Slot", "count", "Count", "Items", "Inventory", "Item", "SelectedItemSlot",
            "Pos", "Motion", "Rotation", "OnGround", "Air", "Fire", "Health", "AbsorptionAmount", "HurtTime",
            "DeathTime", "Age", "NoAI", "PersistenceRequired", "Invulnerable", "XpLevel", "XpP", "XpTotal",
            "foodLevel", "foodSaturationLevel", "BurnTime", "CookTime", "CookTimeTotal", "TransferCooldown",
            "lit_time_remaining", "lit_total_time", "cooking_time_spent", "cooking_total_time");
    private static final Pattern FIELD = Pattern.compile("[A-Za-z][A-Za-z_]{0,30}[0-9]?");
    private static final Pattern PRIVATE = Pattern.compile(
            "pass|secret|token|credential|auth|jwt|session|cookie|key|private|salt|hash|signature|uuid|owner|"
            + "profile|name|account|email|address|host|url|command|text|message|chat|book|sign|path|seed|pin|nonce");
    private final Set<String> fields = new LinkedHashSet<>(STANDARD);
    private final Set<Tag> active = Collections.newSetFromMap(new IdentityHashMap<>());
    private int remaining = 1024;

    NbtProjection(JsonElement extra) {
        if (extra == null) return;
        if (!extra.isJsonArray() || extra.getAsJsonArray().size() > 32) throw invalidFields();
        for (var field : extra.getAsJsonArray()) {
            if (!field.isJsonPrimitive() || !field.getAsJsonPrimitive().isString()) throw invalidFields();
            String name = field.getAsString();
            if (!FIELD.matcher(name).matches() || PRIVATE.matcher(name.toLowerCase(Locale.ROOT).replace("_", "")).find()) {
                throw invalidFields();
            }
            fields.add(name);
        }
    }

    private static BridgeException invalidFields() {
        return BridgeException.badRequest(Protocol.INVALID_REQUEST, "Expected up to 32 non-sensitive NBT field names");
    }

    Map<String, Object> project(CompoundTag root) {
        return compound(root, 0);
    }

    private Map<String, Object> compound(CompoundTag tag, int depth) {
        var result = new LinkedHashMap<String, Object>();
        if (depth >= 8 || remaining <= 0 || !active.add(tag)) return result;
        try {
            // Iterating arbitrary NBT keys could disclose identifiers or visit unbounded maps.
            for (String key : fields) {
                if (remaining <= 0) break;
                Tag value = tag.get(key);
                if (value == null) continue;
                remaining--;
                if (value instanceof NumericTag number && Double.isFinite(number.doubleValue())) {
                    result.put(key, number.box());
                } else if (value instanceof CompoundTag child && !active.contains(child)) {
                    result.put(key, compound(child, depth + 1));
                } else if (value instanceof ListTag list) {
                    projectList(result, key, list, depth);
                } else if (key.equals("id") && value instanceof StringTag text && text.value().length() <= 128) {
                    Identifier id = Identifier.tryParse(text.value());
                    if (id != null && (BuiltInRegistries.ITEM.containsKey(id)
                            || BuiltInRegistries.BLOCK_ENTITY_TYPE.containsKey(id))) {
                        result.put(key, id.toString());
                    }
                }
            }
            return result;
        } finally {
            active.remove(tag);
        }
    }

    private void projectList(Map<String, Object> result, String key, ListTag list, int depth) {
        var values = new ArrayList<>();
        boolean vector = (key.equals("Pos") || key.equals("Motion")) && list.size() == 3
                || key.equals("Rotation") && list.size() == 2;
        for (int i = 0; i < list.size() && i < 128 && remaining > 0; i++) {
            remaining--;
            Tag element = list.get(i);
            if (element instanceof CompoundTag entry) {
                values.add(compound(entry, depth + 1));
            } else if (vector && element instanceof NumericTag number && Double.isFinite(number.doubleValue())) {
                values.add(number.box());
            } else {
                return;
            }
        }
        result.put(key, values);
    }
}
