package dev.wrench.island.gui;

import dev.wrench.island.module.Trajectory;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

import java.util.List;

/** Draws a {@link Trajectory} as a 2D overlay: white path, red when it hits an entity. */
public final class TrajectoryRenderer {
    private static final int WHITE = 0xFFFFFF;
    private static final int RED = 0xFF3B30;
    private static final int[][] EDGES = {
            {0, 1}, {1, 3}, {3, 2}, {2, 0}, {4, 5}, {5, 7}, {7, 6}, {6, 4}, {0, 4}, {1, 5}, {2, 6}, {3, 7}};

    private TrajectoryRenderer() {}

    public static void render(MinecraftClient mc, DrawContext ctx, Trajectory t, Vec3d camPos, float yaw, float pitch,
                              double fov, boolean boxes, boolean faceFill) {
        if (t == null || t.points().size() < 2) return;
        Projector pr = new Projector(camPos, yaw, pitch, fov, mc.getWindow().getScaledWidth(), mc.getWindow().getScaledHeight());
        int rgb = t.entityHit() ? RED : WHITE;
        int solid = Draw.argb(255, rgb);

        List<Vec3d> pts = t.points();
        Vec3d prev = pr.toCamera(pts.get(0));
        for (int i = 1; i < pts.size(); i++) {
            Vec3d cur = pr.toCamera(pts.get(i));
            segment(ctx, pr, prev, cur, solid);
            prev = cur;
        }

        if (faceFill && t.side() != null && t.faceBox() != null) fillFace(ctx, pr, t.faceBox(), t.side(), Draw.argb(0x55, rgb));
        if (boxes) for (Box b : t.boxes()) outline(ctx, pr, b, solid);
        if (t.hitPos() != null) marker(ctx, pr, t.hitPos(), solid);
    }

    private static void segment(DrawContext ctx, Projector pr, Vec3d a, Vec3d b, int color) {
        Vec3d[] c = Projector.clipNear(a, b);
        if (c == null) return;
        line(ctx, pr.screenX(c[0]), pr.screenY(c[0]), pr.screenX(c[1]), pr.screenY(c[1]), color, pr.width(), pr.height());
    }

    private static void outline(DrawContext ctx, Projector pr, Box b, int color) {
        Vec3d[] c = new Vec3d[8];
        for (int i = 0; i < 8; i++) {
            double x = (i & 1) == 0 ? b.minX : b.maxX;
            double y = (i & 2) == 0 ? b.minY : b.maxY;
            double z = (i & 4) == 0 ? b.minZ : b.maxZ;
            c[i] = pr.toCamera(new Vec3d(x, y, z));
        }
        for (int[] e : EDGES) segment(ctx, pr, c[e[0]], c[e[1]], color);
    }

    private static void marker(DrawContext ctx, Projector pr, Vec3d world, int color) {
        Vec3d c = pr.toCamera(world);
        if (c.z < Projector.NEAR) return;
        int x = (int) Math.round(pr.screenX(c)), y = (int) Math.round(pr.screenY(c));
        ctx.fill(x - 3, y, x + 4, y + 1, color);
        ctx.fill(x, y - 3, x + 1, y + 4, color);
    }

    private static void fillFace(DrawContext ctx, Projector pr, Box b, Direction side, int color) {
        Vec3d[] w = faceCorners(b, side);
        double[] xs = new double[4], ys = new double[4];
        for (int i = 0; i < 4; i++) {
            Vec3d c = pr.toCamera(w[i]);
            if (c.z < Projector.NEAR) return;
            xs[i] = pr.screenX(c);
            ys[i] = pr.screenY(c);
        }
        double minY = Math.min(Math.min(ys[0], ys[1]), Math.min(ys[2], ys[3]));
        double maxY = Math.max(Math.max(ys[0], ys[1]), Math.max(ys[2], ys[3]));
        int y0 = (int) Math.max(0, Math.floor(minY));
        int y1 = (int) Math.min(pr.height() - 1, Math.ceil(maxY));
        for (int y = y0; y <= y1; y++) {
            double sy = y + 0.5, lo = Double.MAX_VALUE, hi = -Double.MAX_VALUE;
            for (int i = 0; i < 4; i++) {
                int j = (i + 1) & 3;
                double ay = ys[i], by = ys[j];
                if (ay == by || (sy < ay && sy < by) || (sy > ay && sy > by)) continue;
                double x = xs[i] + (sy - ay) / (by - ay) * (xs[j] - xs[i]);
                lo = Math.min(lo, x);
                hi = Math.max(hi, x);
            }
            if (lo > hi) continue;
            int a = (int) Math.max(0, Math.floor(lo));
            int e = (int) Math.min(pr.width(), Math.ceil(hi));
            if (e > a) ctx.fill(a, y, e, y + 1, color);
        }
    }

    /** The four corners of one face of a box, in perimeter order. */
    static Vec3d[] faceCorners(Box b, Direction side) {
        return switch (side) {
            case UP -> new Vec3d[] {new Vec3d(b.minX, b.maxY, b.minZ), new Vec3d(b.maxX, b.maxY, b.minZ),
                    new Vec3d(b.maxX, b.maxY, b.maxZ), new Vec3d(b.minX, b.maxY, b.maxZ)};
            case DOWN -> new Vec3d[] {new Vec3d(b.minX, b.minY, b.minZ), new Vec3d(b.maxX, b.minY, b.minZ),
                    new Vec3d(b.maxX, b.minY, b.maxZ), new Vec3d(b.minX, b.minY, b.maxZ)};
            case NORTH -> new Vec3d[] {new Vec3d(b.minX, b.minY, b.minZ), new Vec3d(b.maxX, b.minY, b.minZ),
                    new Vec3d(b.maxX, b.maxY, b.minZ), new Vec3d(b.minX, b.maxY, b.minZ)};
            case SOUTH -> new Vec3d[] {new Vec3d(b.minX, b.minY, b.maxZ), new Vec3d(b.maxX, b.minY, b.maxZ),
                    new Vec3d(b.maxX, b.maxY, b.maxZ), new Vec3d(b.minX, b.maxY, b.maxZ)};
            case WEST -> new Vec3d[] {new Vec3d(b.minX, b.minY, b.minZ), new Vec3d(b.minX, b.minY, b.maxZ),
                    new Vec3d(b.minX, b.maxY, b.maxZ), new Vec3d(b.minX, b.maxY, b.minZ)};
            case EAST -> new Vec3d[] {new Vec3d(b.maxX, b.minY, b.minZ), new Vec3d(b.maxX, b.minY, b.maxZ),
                    new Vec3d(b.maxX, b.maxY, b.maxZ), new Vec3d(b.maxX, b.maxY, b.minZ)};
        };
    }

    /** Pixel-stepped line, clipped to the screen; absurdly long lines are skipped. */
    static void line(DrawContext ctx, double x0, double y0, double x1, double y1, int color, int w, int h) {
        double dx = x1 - x0, dy = y1 - y0;
        double len = Math.max(Math.abs(dx), Math.abs(dy));
        if (!(len < 6000.0)) return;
        int steps = Math.max(1, (int) Math.ceil(len));
        for (int i = 0; i <= steps; i++) {
            int x = (int) Math.floor(x0 + dx * i / steps);
            int y = (int) Math.floor(y0 + dy * i / steps);
            if (x < 0 || y < 0 || x >= w || y >= h) continue;
            ctx.fill(x, y, x + 1, y + 1, color);
        }
    }
}
