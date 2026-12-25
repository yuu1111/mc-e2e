package dev.mce2e.scenario;

import java.util.List;
import java.util.Map;

public record WorldFixture(
        String name,
        String description,
        Source source,
        String worldName,
        String template,
        String existingWorld,
        boolean acknowledgeDestructive,
        Generation generation,
        Runtime runtime
) {
    public enum Source {
        NEW, TEMPLATE, EXISTING;

        public static Source parse(String value) {
            return switch (value) {
                case "new" -> NEW;
                case "template" -> TEMPLATE;
                case "existing" -> EXISTING;
                default -> throw new IllegalArgumentException("source must be new, template, or existing");
            };
        }
    }

    public enum WorldType {
        NORMAL("Default"),
        FLAT("Superflat"),
        VOID("Superflat"),
        LARGE_BIOMES("Large Biomes"),
        AMPLIFIED("AMPLIFIED");

        private final String uiLabel;

        WorldType(String uiLabel) {
            this.uiLabel = uiLabel;
        }

        public String uiLabel() {
            return uiLabel;
        }

        public boolean needsFlatCustomize() {
            return this == VOID;
        }

        public static WorldType parse(String value) {
            return switch (value) {
                case "normal" -> NORMAL;
                case "flat" -> FLAT;
                case "void" -> VOID;
                case "large_biomes" -> LARGE_BIOMES;
                case "amplified" -> AMPLIFIED;
                default -> throw new IllegalArgumentException("worldType must be normal, flat, void, large_biomes, or amplified");
            };
        }
    }

    public enum GameMode {
        SURVIVAL("Survival", "survival", false),
        CREATIVE("Creative", "creative", false),
        HARDCORE("Hardcore", "survival", true),
        ADVENTURE("Survival", "adventure", false),
        SPECTATOR("Survival", "spectator", false);

        private final String uiLabel;
        private final String gameTypeName;
        private final boolean hardcore;

        GameMode(String uiLabel, String gameTypeName, boolean hardcore) {
            this.uiLabel = uiLabel;
            this.gameTypeName = gameTypeName;
            this.hardcore = hardcore;
        }

        public String uiLabel() {
            return uiLabel;
        }

        public String gameTypeName() {
            return gameTypeName;
        }

        public boolean hardcore() {
            return hardcore;
        }

        public static GameMode parse(String value) {
            return switch (value) {
                case "survival" -> SURVIVAL;
                case "creative" -> CREATIVE;
                case "hardcore" -> HARDCORE;
                case "adventure" -> ADVENTURE;
                case "spectator" -> SPECTATOR;
                default -> throw new IllegalArgumentException("gameMode must be survival, creative, hardcore, adventure, or spectator");
            };
        }
    }

    public enum Difficulty {
        PEACEFUL("Peaceful", "peaceful"),
        EASY("Easy", "easy"),
        NORMAL("Normal", "normal"),
        HARD("Hard", "hard");

        private final String uiLabel;
        private final String serializedName;

        Difficulty(String uiLabel, String serializedName) {
            this.uiLabel = uiLabel;
            this.serializedName = serializedName;
        }

        public String uiLabel() {
            return uiLabel;
        }

        public String serializedName() {
            return serializedName;
        }

        public static Difficulty parse(String value) {
            return switch (value) {
                case "peaceful" -> PEACEFUL;
                case "easy" -> EASY;
                case "normal" -> NORMAL;
                case "hard" -> HARD;
                default -> throw new IllegalArgumentException("difficulty must be peaceful, easy, normal, or hard");
            };
        }
    }

    public enum Weather {
        CLEAR("clear"),
        RAIN("rain"),
        THUNDER("thunder");

        private final String commandName;

        Weather(String commandName) {
            this.commandName = commandName;
        }

        public String commandName() {
            return commandName;
        }

        public static Weather parse(String value) {
            return switch (value) {
                case "clear" -> CLEAR;
                case "rain" -> RAIN;
                case "thunder" -> THUNDER;
                default -> throw new IllegalArgumentException("weather must be clear, rain, or thunder");
            };
        }
    }

    public enum PlayerGameMode {
        SURVIVAL("survival"),
        CREATIVE("creative"),
        ADVENTURE("adventure"),
        SPECTATOR("spectator");

        private final String serializedName;

        PlayerGameMode(String serializedName) {
            this.serializedName = serializedName;
        }

        public String serializedName() {
            return serializedName;
        }

        public static PlayerGameMode parse(String value) {
            return switch (value) {
                case "survival" -> SURVIVAL;
                case "creative" -> CREATIVE;
                case "adventure" -> ADVENTURE;
                case "spectator" -> SPECTATOR;
                default -> throw new IllegalArgumentException("player.gameMode must be survival, creative, adventure, or spectator");
            };
        }
    }

    public record Generation(
            long seed,
            WorldType worldType,
            boolean structures,
            boolean bonusChest,
            GameMode gameMode,
            Difficulty difficulty,
            boolean allowCheats
    ) {}

    public record Runtime(
            Map<String, String> gamerules,
            List<String> commands,
            Long time,
            Weather weather,
            Boolean tickFreeze,
            SpawnPoint spawnPoint,
            PlayerOptions player,
            Difficulty difficulty,
            Boolean allowCommands,
            PlayerGameMode defaultGameMode
    ) {
        public Runtime {
            gamerules = gamerules == null ? Map.of() : Map.copyOf(gamerules);
            commands = commands == null ? List.of() : List.copyOf(commands);
        }
    }

    public record SpawnPoint(int x, int y, int z, float yaw, float pitch) {}

    public record PlayerOptions(
            Double x,
            Double y,
            Double z,
            Float yaw,
            Float pitch,
            PlayerGameMode gameMode,
            Float health,
            Integer food,
            Float saturation,
            Map<String, String> inventory,
            Integer selectedSlot,
            Boolean clearInventory
    ) {
        public PlayerOptions {
            inventory = inventory == null ? null : Map.copyOf(inventory);
        }
    }
}
