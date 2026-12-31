package dev.mce2e.v1_15_2.game.client;

class MenuInferenceMethods {
    private static List<String> lore(ItemStack stack) {
        CompoundTag display = stack.getTagElement("display");
        if (display == null) {
            return List.of();
        }
        ArrayList<String> lines = new ArrayList<String>();
        for (Tag line : display.getList("Lore", 8)) {
            try {
                Component text = Component.Serializer.fromJson(line.getAsString());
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
