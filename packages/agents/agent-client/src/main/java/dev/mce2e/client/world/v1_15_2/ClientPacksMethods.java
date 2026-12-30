package dev.mce2e.client.world.v1_15_2;

class ClientPacksMethods {
    public static Map<String, List<String>> loaded(Minecraft minecraft) {
        return Map.of("ids", minecraft.getResourcePackRepository().getSelected().stream()
                .map(pack -> pack.getId()).collect(java.util.stream.Collectors.toList()));
    }
}
