package dev.mce2e.v1_19_2.fixture;

import com.mojang.blaze3d.vertex.PoseStack;

class MachineScreenMethods {
    @Override
    public void render(PoseStack graphics, int mouseX, int mouseY, float partialTick);

    @Override
    public void renderBackground(PoseStack g) {
        int cx = width / 2;
        int cy = height / 2;
        fill(g, 0, 0, width, height, 0xff101821);
        fill(g, cx - 110, cy - 84, cx + 110, cy + 68, 0xff243245);
        drawCenteredString(g, font, title, cx, cy - 75, 0xffffffff);
        MachineEntity m = machine();
        if (m == null) {
            drawCenteredString(g, font, "Unavailable", cx, cy, 0xffec8064);
            return;
        }
        for (Region r : regions()) {
            int x = r.x();
            int y = r.y();
            int w = r.width();
            int h = r.height();
            fill(g, x, y, x + w, y + h, 0xff142131);
            String label = r.info().name() + " " + r.info().value();
            switch (r.info().id()) {
                case "gauge" -> {
                    fill(g, x, y, x + w * m.energy() / 100, y + 5, 0xff50ef98);
                    fill(g, x, y + h - 5, x + w * m.phase() / 10, y + h, 0xffffb754);
                    label += "   Phase " + m.phase() + "/10";
                }
                case "slider" -> {
                    int thumb = x + (w - 6) * m.level() / 10;
                    fill(g, x, y + h - 4, thumb, y + h, 0xff408aab);
                    fill(g, thumb, y + h - 6, thumb + 6, y + h, 0xff70deff);
                }
                case "list" -> label = "Page " + m.page() + " / 3";
                case "player" -> label = "To player";
            }
            drawCenteredString(g, font, label, x + w / 2, y + h / 2 - 4, 0xffffffff);
        }
    }
}
