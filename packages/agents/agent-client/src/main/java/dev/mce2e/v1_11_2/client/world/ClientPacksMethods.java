package dev.mce2e.v1_11_2.client.world;

class ClientPacksMethods {
    public static Map<String, List<String>> loaded(Minecraft minecraft) {
        net.minecraft.client.resources.ResourcePackRepository repository = minecraft.getResourcePackRepository();
        List<String> names = new java.util.ArrayList<>();
        names.add(repository.rprDefaultResourcePack.getPackName());
        for (net.minecraft.client.resources.ResourcePackRepository.Entry entry : repository.getRepositoryEntries()) {
            names.add(entry.getResourcePackName());
        }
        if (repository.getResourcePackInstance() != null) {
            names.add(repository.getResourcePackInstance().getPackName());
        }
        return Map.of("ids", names);
    }
}
