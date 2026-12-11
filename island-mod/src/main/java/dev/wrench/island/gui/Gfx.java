package dev.wrench.island.gui;

import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;

/**
 * Smooth (anti-aliased) 2D primitives. Everything is drawn in real framebuffer pixels:
 * begin() scales the GUI matrix by 1/guiScale, so one unit here is one physical pixel and the menu
 * looks the same at every GUI scale.
 *
 * Rounded shapes are NOT built from thousands of 1px fills any more (that made every frame submit ~20k GUI
 * elements and dropped the FPS to 10-20). Corners come from pre-rendered anti-aliased atlases
 * (textures/gui/circle.png, ring1..3.png): one rounded rect = 4 corner quads + up to 3 plain fills.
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

    private static final Identifier CIRCLE = Identifier.of("wrenchisland", "textures/gui/circle.png");
    private static final Identifier[] RING = {
        Identifier.of("wrenchisland", "textures/gui/ring1.png"),
        Identifier.of("wrenchisland", "textures/gui/ring2.png"),
        Identifier.of("wrenchisland", "textures/gui/ring3.png")
    };
    private static final int MAXR = 48, ATLAS_W = 2 * MAXR, ATLAS_H = MAXR * (MAXR + 1);

    /** Row where the circle of radius r starts in the atlas (circle r occupies 2r rows). */
    private static int off(int r) { return r * (r - 1); }

    private static void tex(DrawContext ctx, Identifier id, int x, int y, int u, int v, int w, int h, int color) {
        int a = Math.round(((color >>> 24) & 255) * alpha);
        if (a <= 0 || w <= 0 || h <= 0) return;
        ctx.drawTexture(RenderPipelines.GUI_TEXTURED, id, x, y, (float) u, (float) v, w, h, w, h, ATLAS_W, ATLAS_H,
            (a << 24) | (color & 0xFFFFFF));
    }

    private static int radius(float r, int w, int h) {
        return Math.min(MAXR, Math.min(Math.round(r), Math.min(w, h) / 2));
    }

    static void rr(DrawContext ctx, int x, int y, int w, int h, float r, int color) {
        if (w <= 0 || h <= 0) return;
        int ri = radius(r, w, h);
        if (ri < 1) { fill(ctx, x, y, x + w, y + h, color); return; }
        int o = off(ri);
        tex(ctx, CIRCLE, x, y, 0, o, ri, ri, color);
        tex(ctx, CIRCLE, x + w - ri, y, ri, o, ri, ri, color);
        tex(ctx, CIRCLE, x, y + h - ri, 0, o + ri, ri, ri, color);
        tex(ctx, CIRCLE, x + w - ri, y + h - ri, ri, o + ri, ri, ri, color);
        fill(ctx, x + ri, y, x + w - ri, y + h, color);
        fill(ctx, x, y + ri, x + ri, y + h - ri, color);
        fill(ctx, x + w - ri, y + ri, x + w, y + h - ri, color);
    }

    /** Ring of thickness t (1..3 px) whose outer edge is the rounded rect (x,y,w,h,r). */
    static void ring(DrawContext ctx, int x, int y, int w, int h, float r, int t, int color) {
        if (w <= 0 || h <= 0 || t <= 0) return;
        t = Math.min(3, t);
        int ri = radius(r, w, h);
        if (ri < 1) {
            fill(ctx, x, y, x + w, y + t, color);
            fill(ctx, x, y + h - t, x + w, y + h, color);
            fill(ctx, x, y + t, x + t, y + h - t, color);
            fill(ctx, x + w - t, y + t, x + w, y + h - t, color);
            return;
        }
        Identifier id = RING[t - 1];
        int o = off(ri);
        tex(ctx, id, x, y, 0, o, ri, ri, color);
        tex(ctx, id, x + w - ri, y, ri, o, ri, ri, color);
        tex(ctx, id, x, y + h - ri, 0, o + ri, ri, ri, color);
        tex(ctx, id, x + w - ri, y + h - ri, ri, o + ri, ri, ri, color);
        fill(ctx, x + ri, y, x + w - ri, y + t, color);
        fill(ctx, x + ri, y + h - t, x + w - ri, y + h, color);
        fill(ctx, x, y + ri, x + t, y + h - ri, color);
        fill(ctx, x + w - t, y + ri, x + w, y + h - ri, color);
    }

    static void disc(DrawContext ctx, float cx, float cy, float r, int color) {
        int ri = Math.min(MAXR, Math.round(r));
        if (ri < 1) return;
        int o = off(ri), d = 2 * ri;
        tex(ctx, CIRCLE, Math.round(cx) - ri, Math.round(cy) - ri, 0, o, d, d, color);
    }
}
