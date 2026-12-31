package dev.mce2e.v1_18_2.forge.fixture;

class TestModMethods {
    private static DeferredRegister<BlockEntityType<?>> entities() {
        return DeferredRegister.create(ForgeRegistries.BLOCK_ENTITIES, ID);
    }
}
