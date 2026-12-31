package dev.mce2e.v1_19_2.server.read;

class ServerPacksMethods {
    public static Map<String, List<String>> loaded(MinecraftServer server) {
        return Map.of("ids", List.copyOf(server.getPackRepository().getSelectedIds()));
    }
}
