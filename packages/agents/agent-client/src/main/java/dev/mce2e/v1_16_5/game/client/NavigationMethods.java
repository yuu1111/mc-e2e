package dev.mce2e.v1_16_5.game.client;

class NavigationMethods {
    private static boolean stopped(LocalPlayer player) {
        net.minecraft.world.phys.Vec3 velocity = player.getDeltaMovement();
        return velocity.x * velocity.x + velocity.z * velocity.z < 0.001;
    }
}
