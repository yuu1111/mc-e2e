package dev.mce2e.client.world.v1_19_2;

class ClientPacksMethods {
    public static Map<String, List<String>> loaded(Minecraft minecraft) {
        return Map.of("ids", List.copyOf(minecraft.getResourcePackRepository().getSelectedIds()));
    }
}
