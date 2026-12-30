package dev.mce2e.server.read.v1_19_2;

class ServerPacksMethods {
    public static Map<String, List<String>> loaded(MinecraftServer server) {
        return Map.of("ids", List.copyOf(server.getPackRepository().getSelectedIds()));
    }
}
