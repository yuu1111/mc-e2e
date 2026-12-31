package dev.mce2e.game.client.v1_14_4;

import com.mojang.blaze3d.platform.InputConstants;

class GameplayMethods {
    static void setDown(KeyMapping key, boolean down) {
        KeyMapping.set(InputConstants.getKey(key.saveString()), down);
    }

    private static boolean consumesAction(InteractionResult result) {
        return result == InteractionResult.SUCCESS;
    }
}
