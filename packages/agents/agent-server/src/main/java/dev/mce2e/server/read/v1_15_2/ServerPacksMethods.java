package dev.mce2e.server.read.v1_15_2;

class ServerPacksMethods {
    public static Map<String, List<String>> loaded(MinecraftServer server) {
        return Map.of("ids", server.getPackRepository().getSelected().stream()
                .map(pack -> pack.getId()).collect(java.util.stream.Collectors.toList()));
    }
}
