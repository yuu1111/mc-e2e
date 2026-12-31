package dev.mce2e.v1_14_4.game.client;

import com.mojang.blaze3d.platform.InputConstants;

class GameplayMethods {
    static void setDown(KeyMapping key, boolean down) {
        KeyMapping.set(InputConstants.getKey(key.saveString()), down);
    }

    private static boolean consumesAction(InteractionResult result) {
        return result == InteractionResult.SUCCESS;
    }
}
