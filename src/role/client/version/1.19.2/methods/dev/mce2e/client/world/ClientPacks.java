package dev.mce2e.client.world;

class ClientPacks {
    public static Map<String, List<String>> loaded(Minecraft minecraft) {
        return Map.of("ids", List.copyOf(minecraft.getResourcePackRepository().getSelectedIds()));
    }
}
