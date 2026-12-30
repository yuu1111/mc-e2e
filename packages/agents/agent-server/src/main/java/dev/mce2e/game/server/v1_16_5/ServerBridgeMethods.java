package dev.mce2e.game.server.v1_16_5;

class ServerBridgeMethods {
    private static void allowCommands(WorldData data, boolean allowCommands) {
        ((WorldSettingsAccess) data).mce2e$settings(new LevelSettings(data.getLevelName(), data.getGameType(),
                data.isHardcore(), data.getDifficulty(), allowCommands, data.getGameRules(), data.getDataPackConfig()));
    }

    private static void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher) {
        TickFreeze.register(dispatcher);
    }

    static Inventory inventory(ServerPlayer player) {
        return player.inventory;
    }

    private static int mainSlots(Inventory inventory) {
        return inventory.items.size();
    }

    private static float yaw(ServerPlayer player) {
        return player.yRot;
    }

    private static float pitch(ServerPlayer player) {
        return player.xRot;
    }

    private static boolean canStack(ItemStack stack, ItemStack existing) {
        return ItemStack.isSame(stack, existing) && ItemStack.tagMatches(stack, existing);
    }

    private static CommandSourceStack commandSource(CommandSourceStack base, CommandSource collector) {
        return new CommandSourceStack(collector, base.getPosition(), base.getRotation(), base.getLevel(), 4,
                base.getTextName(), base.getDisplayName(), base.getServer(), base.getEntity());
    }

    private static boolean entityTicking(ServerLevel level, BlockPos target) {
        return level.getChunkSource().isEntityTickingChunk(new ChunkPos(target));
    }
}
