package dev.mce2e.v1_15_2.game.client;

class NavigationMethods {
    private boolean grounded() {
        return player.onGround;
    }

    private BlockPos startPosition() {
        return player.getCommandSenderBlockPosition();
    }
}
