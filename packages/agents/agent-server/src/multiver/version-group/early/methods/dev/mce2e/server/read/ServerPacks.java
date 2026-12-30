package dev.mce2e.server.read;

class ServerPacks {
    public static Map<String, List<String>> loaded(MinecraftServer server) {
        return Map.of("ids", List.copyOf(server.getPackRepository().getSelectedIds()));
    }
}
