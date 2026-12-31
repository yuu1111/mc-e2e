package dev.mce2e.game.client.mixin.v1_14_4;

class ItemDrawMixinMethods {
    @Inject(method = "renderGuiItem(Lnet/minecraft/world/item/ItemStack;IILnet/minecraft/client/resources/model/BakedModel;)V",
            at = @At("HEAD"))
    private void mce2e$item(ItemStack stack, int x, int y, BakedModel model, CallbackInfo ci) {
        if (!DrawCapture.active() || stack.isEmpty()) {
            return;
        }
        Map<String, Object> entry = DrawCapture.add("item", x, y, 16, 16);
        if (entry != null) {
            entry.put("item", Registry.ITEM.getKey(stack.getItem()).toString());
            entry.put("count", stack.getCount());
        }
    }
}
