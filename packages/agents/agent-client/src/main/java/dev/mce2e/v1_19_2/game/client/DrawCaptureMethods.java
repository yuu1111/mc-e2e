package dev.mce2e.v1_19_2.game.client;

import com.mojang.math.Matrix4f;
import com.mojang.math.Vector4f;

class DrawCaptureMethods {
    public static void text(Matrix4f pose, String kind, String text, int x, int y, int w, int h);

    public static Map<String, Object> add(Matrix4f pose, String kind, int x, int y, int w, int h) {
        if (!active()) {
            return null;
        }
        if (entries.size() >= 8192) {
            truncated = true;
            return null;
        }
        Vector4f a = new Vector4f(x, y, 0, 1);
        Vector4f b = new Vector4f(x + w, y + h, 0, 1);
        a.transform(pose);
        b.transform(pose);
        return bounds(kind, a.x(), a.y(), b.x(), b.y());
    }
}
