package dev.mce2e.game.client.mixin.v1_12_2;

class ItemDrawMixinMethods {
    @Inject(method = "renderItemModelIntoGUI(Lnet/minecraft/item/ItemStack;IILnet/minecraft/client/renderer/block/model/IBakedModel;)V",
            at = @At("HEAD"))
    private void mce2e$item(ItemStack stack, int x, int y, BakedModel model, CallbackInfo ci) {
        if (!DrawCapture.active() || stack.isEmpty()) {
            return;
        }
        Map<String, Object> entry = DrawCapture.add("item", x, y, 16, 16);
        if (entry != null) {
            entry.put("item", stack.getItem().getRegistryName().toString());
            entry.put("count", stack.getCount());
        }
    }
}
