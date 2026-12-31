package dev.mce2e.game.client.v1_12_2;

import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.Minecraft;
import java.util.ArrayList;
import java.util.List;

public final class TextFields {
    private static GuiScreen owner;
    private static final List<GuiTextField> FIELDS = new ArrayList<>();

    private TextFields() {}

    public static void record(GuiTextField field) {
        GuiScreen screen = Minecraft.getMinecraft().currentScreen;
        if (screen != null && !fields(screen).contains(field)) {
            FIELDS.add(field);
        }
    }

    static List<GuiTextField> fields(GuiScreen screen) {
        if (owner != screen) {
            owner = screen;
            FIELDS.clear();
        }
        return FIELDS;
    }
}
