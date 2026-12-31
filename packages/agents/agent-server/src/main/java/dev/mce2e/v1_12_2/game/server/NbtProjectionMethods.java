package dev.mce2e.v1_12_2.game.server;

import dev.mce2e.game.server.mixin.LongArrayAccess;
import net.minecraft.nbt.NBTTagByte;
import net.minecraft.nbt.NBTTagByteArray;
import net.minecraft.nbt.NBTTagInt;
import net.minecraft.nbt.NBTTagIntArray;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagLong;

class NbtProjectionMethods {
    private static Number number(NumericTag value) {
        switch (value.getId()) {
            case 1: return value.getByte();
            case 2: return value.getShort();
            case 3: return value.getInt();
            case 4: return value.getLong();
            case 5: return value.getFloat();
            case 6: return value.getDouble();
            default: throw new IllegalArgumentException("Unknown numeric tag: " + value.getId());
        }
    }

    private static int size(Tag tag) {
        switch (tag.getId()) {
            case 7: return ((NBTTagByteArray) tag).getByteArray().length;
            case 9: return ((NBTTagList) tag).tagCount();
            case 11: return ((NBTTagIntArray) tag).getIntArray().length;
            case 12: return ((LongArrayAccess) tag).mce2e$values().length;
            default: throw new IllegalArgumentException("Unknown list tag: " + tag.getId());
        }
    }

    private static Tag element(Tag tag, int index) {
        switch (tag.getId()) {
            case 7: return new NBTTagByte(((NBTTagByteArray) tag).getByteArray()[index]);
            case 9: return ((NBTTagList) tag).get(index);
            case 11: return new NBTTagInt(((NBTTagIntArray) tag).getIntArray()[index]);
            case 12: return new NBTTagLong(((LongArrayAccess) tag).mce2e$values()[index]);
            default: throw new IllegalArgumentException("Unknown list tag: " + tag.getId());
        }
    }
}
