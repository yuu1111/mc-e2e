package dev.mce2e.v1_19_2.client.world;

class ClientPacksMethods {
    public static Map<String, List<String>> loaded(Minecraft minecraft) {
        return Map.of("ids", List.copyOf(minecraft.getResourcePackRepository().getSelectedIds()));
    }
}
