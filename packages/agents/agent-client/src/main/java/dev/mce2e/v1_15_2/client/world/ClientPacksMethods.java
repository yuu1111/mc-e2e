package dev.mce2e.v1_15_2.client.world;

class ClientPacksMethods {
    public static Map<String, List<String>> loaded(Minecraft minecraft) {
        return Map.of("ids", minecraft.getResourcePackRepository().getSelected().stream()
                .map(pack -> pack.getId()).collect(java.util.stream.Collectors.toList()));
    }
}
