package dev.wrench.island.gui;

import net.minecraft.client.gui.DrawContext;

/**
 * Smooth (anti-aliased) 2D primitives. Everything is drawn in real framebuffer pixels:
 * begin() scales the GUI matrix by 1/guiScale, so one unit here is one physical pixel and the menu
 * looks the same at every GUI scale. Edge pixels of rounded shapes get partial alpha.
 */
final class Gfx {
    static float alpha = 1f;
    private static double g = 1.0;

    private Gfx() {}

    static int c(int a, int rgb) { return (Math.max(0, Math.min(255, a)) << 24) | (rgb & 0xFFFFFF); }

    static int lerp(int c0, int c1, float t) {
        t = Math.max(0f, Math.min(1f, t));
        int a = Math.round(((c0 >>> 24) & 255) * (1 - t) + ((c1 >>> 24) & 255) * t);
        int r = Math.round(((c0 >> 16) & 255) * (1 - t) + ((c1 >> 16) & 255) * t);
        int gg = Math.round(((c0 >> 8) & 255) * (1 - t) + ((c1 >> 8) & 255) * t);
        int b = Math.round((c0 & 255) * (1 - t) + (c1 & 255) * t);
        return (a << 24) | (r << 16) | (gg << 8) | b;
    }

    static void begin(DrawContext ctx, double guiScale) {
        g = guiScale;
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().scale((float) (1.0 / g), (float) (1.0 / g));
    }

    static void end(DrawContext ctx) { ctx.getMatrices().popMatrix(); }

    /** Scissor in physical pixels. The scissor is set while the matrix is the identity, so it is exact. */
    static void clip(DrawContext ctx, int x0, int y0, int x1, int y1) {
        ctx.getMatrices().popMatrix();
        ctx.enableScissor((int) Math.floor(x0 / g), (int) Math.floor(y0 / g), (int) Math.ceil(x1 / g), (int) Math.ceil(y1 / g));
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().scale((float) (1.0 / g), (float) (1.0 / g));
    }

    static void unclip(DrawContext ctx) { ctx.disableScissor(); }

    static void fill(DrawContext ctx, int x0, int y0, int x1, int y1, int color) {
        if (x1 <= x0 || y1 <= y0) return;
        int a = Math.round(((color >>> 24) & 255) * alpha);
        if (a <= 0) return;
        ctx.fill(x0, y0, x1, y1, (a << 24) | (color & 0xFFFFFF));
    }

    private static void px(DrawContext ctx, int x, int y, int color, float cover) {
        int a = Math.round(((color >>> 24) & 255) * cover * alpha);
        if (a <= 0) return;
        ctx.fill(x, y, x + 1, y + 1, (a << 24) | (color & 0xFFFFFF));
    }

    /** Horizontal run on row y with fractional coverage at both ends. */
    private static void span(DrawContext ctx, int y, float x0, float x1, int color) {
        if (x1 <= x0) return;
        int i0 = (int) Math.floor(x0), i1 = (int) Math.floor(x1);
        if (i0 == i1) { px(ctx, i0, y, color, x1 - x0); return; }
        int start = i0;
        float lf = x0 - i0;
        if (lf > 0.001f) { px(ctx, i0, y, color, 1f - lf); start = i0 + 1; }
        if (i1 > start) fill(ctx, start, y, i1, y + 1, color);
        float rf = x1 - i1;
        if (rf > 0.001f) px(ctx, i1, y, color, rf);
    }

    private static float inset(float r, int i) {
        if (i >= r) return 0f;
        float dy = r - (i + 0.5f);
        return r - (float) Math.sqrt(Math.max(0f, r * r - dy * dy));
    }

    static void rr(DrawContext ctx, int x, int y, int w, int h, float r, int color) {
        if (w <= 0 || h <= 0) return;
        r = Math.min(r, Math.min(w, h) / 2f);
        if (r < 0.75f) { fill(ctx, x, y, x + w, y + h, color); return; }
        int rc = Math.min((int) Math.ceil(r), h / 2);
        fill(ctx, x, y + rc, x + w, y + h - rc, color);
        for (int i = 0; i < rc; i++) {
            float in = inset(r, i);
            span(ctx, y + i, x + in, x + w - in, color);
            span(ctx, y + h - 1 - i, x + in, x + w - in, color);
        }
    }

    /** Ring of integer thickness t whose outer edge is the rounded rect (x,y,w,h,r). */
    static void ring(DrawContext ctx, int x, int y, int w, int h, float r, int t, int color) {
        if (w <= 0 || h <= 0 || t <= 0) return;
        r = Math.min(r, Math.min(w, h) / 2f);
        if (r < 0.75f) {
            fill(ctx, x, y, x + w, y + t, color);
            fill(ctx, x, y + h - t, x + w, y + h, color);
            fill(ctx, x, y + t, x + t, y + h - t, color);
            fill(ctx, x + w - t, y + t, x + w, y + h - t, color);
            return;
        }
        int rc = Math.min((int) Math.ceil(r), h / 2);
        float ri = Math.max(0f, r - t);
        for (int i = 0; i < rc; i++) {
            float oin = inset(r, i);
            float ox0 = x + oin, ox1 = x + w - oin;
            for (int side = 0; side < 2; side++) {
                int row = side == 0 ? y + i : y + h - 1 - i;
                int j = i - t;
                if (j < 0) { span(ctx, row, ox0, ox1, color); continue; }
                float iin = ri <= 0f ? 0f : inset(ri, j);
                float ix0 = x + t + iin, ix1 = x + w - t - iin;
                span(ctx, row, ox0, ix0, color);
                span(ctx, row, ix1, ox1, color);
            }
        }
        fill(ctx, x, y + rc, x + t, y + h - rc, color);
        fill(ctx, x + w - t, y + rc, x + w, y + h - rc, color);
    }

    static void disc(DrawContext ctx, float cx, float cy, float r, int color) {
        if (r <= 0f) return;
        int y0 = (int) Math.floor(cy - r), y1 = (int) Math.ceil(cy + r);
        for (int y = y0; y < y1; y++) {
            float dy = (y + 0.5f) - cy;
            float ady = Math.abs(dy);
            if (ady >= r) continue;
            float dx = (float) Math.sqrt(r * r - dy * dy);
            float cover = Math.min(1f, r - ady + 0.5f);
            int col = cover >= 1f ? color : (Math.round(((color >>> 24) & 255) * cover) << 24) | (color & 0xFFFFFF);
            span(ctx, y, cx - dx, cx + dx, col);
        }
    }
}
