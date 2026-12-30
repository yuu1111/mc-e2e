package dev.mce2e.game.client.v1_16_5;

class NavigationMethods {
    private static boolean stopped(LocalPlayer player) {
        net.minecraft.world.phys.Vec3 velocity = player.getDeltaMovement();
        return velocity.x * velocity.x + velocity.z * velocity.z < 0.001;
    }
}
