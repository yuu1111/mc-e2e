package dev.mce2e.v1_12_2.game.client;

import dev.mce2e.game.client.mixin.ScreenInputAccess;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.item.Item;

class MenuInferenceMethods {
    private static ItemStack probeStack(String item) {
        ResourceLocation key = new ResourceLocation(item);
        return Item.REGISTRY.containsKey(key) ? new ItemStack(Item.REGISTRY.getObject(key)) : null;
    }

    private static String itemName(ItemStack stack) {
        return stack.getHoverName();
    }

    private static boolean click(Screen screen, double x, double y) {
        return LwjglInput.click(screen, (int) x, (int) y, 0);
    }

    private static void release(Screen screen, double x, double y) {
        ((ScreenInputAccess) screen).mce2e$mouseReleased((int) x, (int) y, 0);
    }

    private static List<String> lore(ItemStack stack) {
        CompoundTag display = stack.getSubCompound("display");
        if (display == null) {
            return List.of();
        }
        NBTTagList lore = display.getTagList("Lore", 8);
        ArrayList<String> lines = new ArrayList<>();
        for (int i = 0; i < lore.tagCount(); i++) {
            lines.add(lore.getStringTagAt(i));
        }
        return lines;
    }
}
