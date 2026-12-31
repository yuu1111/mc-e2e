package dev.mce2e.v1_19_2.fixture;

import net.minecraft.world.level.material.Material;

class TestModMethods {
    private static BlockBehaviour.Properties properties() {
        return BlockBehaviour.Properties.of(Material.STONE);
    }
}
