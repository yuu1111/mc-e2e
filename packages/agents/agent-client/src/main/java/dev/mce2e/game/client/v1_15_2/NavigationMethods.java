package dev.mce2e.game.client.v1_15_2;

class NavigationMethods {
    private boolean grounded() {
        return player.onGround;
    }

    private BlockPos startPosition() {
        return player.getCommandSenderBlockPosition();
    }
}
