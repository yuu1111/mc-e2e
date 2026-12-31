package dev.mce2e.game.client.v1_13_2;

class IntegratedWorldCreatorMethods {
    private static Difficulty difficulty(String name) {
        for (Difficulty value : Difficulty.values()) {
            if (value.name().equalsIgnoreCase(name)) {
                return value;
            }
        }
        return null;
    }
}
