package dev.mce2e.client.world.v1_12_2;

class ClientPacksMethods {
    public static Map<String, List<String>> loaded(Minecraft minecraft) {
        net.minecraft.client.resources.ResourcePackRepository repository = minecraft.getResourcePackRepository();
        List<String> names = new java.util.ArrayList<>();
        names.add(repository.rprDefaultResourcePack.getPackName());
        for (net.minecraft.client.resources.ResourcePackRepository.Entry entry : repository.getRepositoryEntries()) {
            names.add(entry.getResourcePackName());
        }
        if (repository.getServerResourcePack() != null) {
            names.add(repository.getServerResourcePack().getPackName());
        }
        return Map.of("ids", names);
    }
}
