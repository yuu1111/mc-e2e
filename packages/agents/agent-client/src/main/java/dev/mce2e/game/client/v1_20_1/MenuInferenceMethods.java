package dev.mce2e.game.client.v1_20_1;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.MutableComponent;

class MenuInferenceMethods {
    private static List<String> lore(ItemStack stack) {
        CompoundTag display = stack.getTagElement("display");
        if (display == null) {
            return List.of();
        }
        ArrayList<String> lines = new ArrayList<String>();
        for (Tag line : display.getList("Lore", Tag.TAG_STRING)) {
            try {
                MutableComponent text = Component.Serializer.fromJson(line.getAsString());
                if (text != null) {
                    lines.add(text.getString());
                }
            } catch (com.google.gson.JsonParseException ignored) {
                continue;
            }
        }
        return lines;
    }
}
