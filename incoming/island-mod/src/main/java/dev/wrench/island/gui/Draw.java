package dev.wrench.island.gui;

import net.minecraft.client.gui.DrawContext;

final class Draw {
    private Draw() {}

    static int argb(int alpha, int rgb) {
        return (Math.max(0, Math.min(255, alpha)) << 24) | (rgb & 0xFFFFFF);
    }

    static void roundRect(DrawContext c, int x, int y, int w, int h, int r, int color) {
        if (w <= 0 || h <= 0) return;
        r = Math.min(r, Math.min(w, h) / 2);
        for (int i = 0; i < h; i++) {
            int d = Math.min(i, h - 1 - i);
            int inset = 0;
            if (d < r) {
                double dy = r - d - 0.5;
                inset = (int) Math.round(r - Math.sqrt(Math.max(0, (double) r * r - dy * dy)));
            }
            c.fill(x + inset, y + i, x + w - inset, y + i + 1, color);
        }
    }

    static void circle(DrawContext c, float cx, float cy, float r, int color) {
        int ir = (int) Math.ceil(r);
        for (int dy = -ir; dy <= ir; dy++) {
            int dx = (int) Math.round(Math.sqrt(Math.max(0, r * r - dy * dy)));
            c.fill(Math.round(cx) - dx, Math.round(cy) + dy, Math.round(cx) + dx + 1, Math.round(cy) + dy + 1, color);
        }
    }
}
