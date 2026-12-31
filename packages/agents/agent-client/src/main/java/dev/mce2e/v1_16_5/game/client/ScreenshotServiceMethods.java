package dev.mce2e.v1_16_5.game.client;

class ScreenshotServiceMethods {
    private static RenderTarget createTarget(RenderTarget main) {
        return new RenderTarget(main.width, main.height, true, Minecraft.ON_OSX);
    }

    private static NativeImage captureTarget(RenderTarget target) {
        return Screenshot.takeScreenshot(target.width, target.height, target);
    }
}
