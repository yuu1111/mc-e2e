package dev.mce2e.v1_16_5.game.client;

class GameplayMethods {
    static float yaw(LocalPlayer player) {
        return player.yRot;
    }

    static float pitch(LocalPlayer player) {
        return player.xRot;
    }

    static void rotate(LocalPlayer player, float yaw, float pitch) {
        player.yRot = yaw;
        player.xRot = pitch;
    }

    private Vec3 eyePosition() {
        return player.getEyePosition(1.0F);
    }

    private static boolean removed(Entity target) {
        return target.removed;
    }
}
