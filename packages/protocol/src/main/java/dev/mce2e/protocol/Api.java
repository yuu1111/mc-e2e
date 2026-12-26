package dev.mce2e.protocol;

import java.util.List;
import java.util.Map;

public final class Api {
    private Api() {}

    public record Success(boolean ok, Object data) {}

    public record Failure(boolean ok, Error error) {}

    public record Error(String code, String message, Map<String, Object> details) {}

    public record Health(String status, String protocolVersion, String side, String modId, String modVersion) {}

    public record ClientState(
            boolean inWorld,
            String screen,
            String screenTitle,
            String player,
            String dimension,
            boolean integratedServer,
            String overlay,
            Double playerX,
            Double playerY,
            Double playerZ,
            Float yaw,
            Float pitch,
            Integer loadedChunks,
            Integer maxChunks,
            Integer renderDistance,
            Integer expectedChunks,
            Boolean chunksLoaded,
            Boolean sectionQueueEmpty,
            Boolean playerSectionCompiled,
            Boolean footingSectionRendered,
            Boolean titleFadeComplete,
            Boolean firstPersonSettled,
            Boolean notificationsClear,
            Boolean headless,
            Boolean windowHidden,
            Boolean windowFocused,
            Boolean windowMouseGrabbed,
            Boolean windowMouseRelativeMode
    ) {}

    public record ScreenSnapshot(String screen, String title, int width, int height, UiNode root) {}

    public record UiNode(
            String path,
            String type,
            String kind,
            String label,
            String labelKey,
            String labelType,
            int x,
            int y,
            int width,
            int height,
            boolean enabled,
            boolean visible,
            boolean focused,
            String value,
            SemanticUi.Info semantic,
            List<UiNode> children
    ) {}

    public record ClickResult(String path, String type, String label, String screenAfter) {}

    public record TextResult(String path, String type, String value) {}

    public record KeyResult(String key, boolean handled, String screenAfter) {}

    public record ServerState(
            int minecraftServerPort,
            int tick,
            String dimension,
            List<String> dimensions,
            List<PlayerInfo> players,
            TimeInfo time,
            WeatherInfo weather,
            long seed,
            String worldType,
            boolean generateStructures,
            boolean bonusChest,
            String difficulty,
            boolean allowCommands,
            boolean hardcore,
            String defaultGameMode,
            boolean tickFrozen,
            Map<String, String> gameRules,
            SpawnPoint spawnPoint
    ) {}

    public record PlayerInfo(
            String name,
            String uuid,
            String dimension,
            double x,
            double y,
            double z,
            float yaw,
            float pitch,
            String gameMode,
            float health,
            boolean attackReady,
            int food,
            float saturation,
            int selectedSlot,
            Map<String, String> inventory
    ) {}

    public record SpawnPoint(int x, int y, int z, float yaw, float pitch) {}

    public record TimeInfo(long gameTime, long dayTime) {}

    public record WeatherInfo(boolean raining, boolean thundering, float rainLevel, float thunderLevel) {}

    public record CommandResult(boolean success, int result, List<String> output) {}
}
