package dev.mce2e.game.client.v1_16_5;

class ScreenshotServiceMethods {
    private static RenderTarget createTarget(RenderTarget main) {
        return new RenderTarget(main.width, main.height, true, Minecraft.ON_OSX);
    }

    private static NativeImage captureTarget(RenderTarget target) {
        return Screenshot.takeScreenshot(target.width, target.height, target);
    }
}
