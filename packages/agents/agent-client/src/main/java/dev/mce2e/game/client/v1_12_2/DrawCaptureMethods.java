package dev.mce2e.game.client.v1_12_2;


class DrawCaptureMethods {
    public static void begin(Screen screen) {
        entries.clear();
        TextFields.fields(screen).clear();
        recording = screen != null;
        owner = screen;
        truncated = false;
    }
}
