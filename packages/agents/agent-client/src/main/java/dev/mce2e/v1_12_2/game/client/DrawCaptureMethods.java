package dev.mce2e.v1_12_2.game.client;


class DrawCaptureMethods {
    public static void begin(Screen screen) {
        entries.clear();
        TextFields.fields(screen).clear();
        recording = screen != null;
        owner = screen;
        truncated = false;
    }
}
