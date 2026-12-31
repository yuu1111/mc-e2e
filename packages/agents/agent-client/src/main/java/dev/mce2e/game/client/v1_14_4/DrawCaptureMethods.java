package dev.mce2e.game.client.v1_14_4;

class DrawCaptureMethods {
    public static void text(String kind, String text, int x, int y, int w, int h) {
        if (text.isEmpty()) {
            return;
        }
        Map<String, Object> entry = add(kind, x, y, w, h);
        if (entry == null) {
            return;
        }
        entry.put("text", text);
        Matcher page = PAGE.matcher(text);
        if (page.matches() && Integer.parseInt(page.group(1)) <= Integer.parseInt(page.group(2))) {
            entry.put("page", Integer.parseInt(page.group(1)));
            entry.put("pages", Integer.parseInt(page.group(2)));
        }
    }

    public static Map<String, Object> add(String kind, int x, int y, int w, int h) {
        if (!active()) {
            return null;
        }
        if (entries.size() >= 8192) {
            truncated = true;
            return null;
        }
        return bounds(kind, x, y, x + w, y + h);
    }
}
