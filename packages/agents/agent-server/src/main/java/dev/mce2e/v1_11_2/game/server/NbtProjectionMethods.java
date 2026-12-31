package dev.mce2e.v1_11_2.game.server;

class NbtProjectionMethods {
    private static int size(Tag tag) {
        switch (tag.getId()) {
            case 7: return ((NBTTagByteArray) tag).getByteArray().length;
            case 9: return ((NBTTagList) tag).tagCount();
            case 11: return ((NBTTagIntArray) tag).getIntArray().length;
            default: throw new IllegalArgumentException("Unknown list tag: " + tag.getId());
        }
    }

    private static Tag element(Tag tag, int index) {
        switch (tag.getId()) {
            case 7: return new NBTTagByte(((NBTTagByteArray) tag).getByteArray()[index]);
            case 9: return ((NBTTagList) tag).get(index);
            case 11: return new NBTTagInt(((NBTTagIntArray) tag).getIntArray()[index]);
            default: throw new IllegalArgumentException("Unknown list tag: " + tag.getId());
        }
    }
}
