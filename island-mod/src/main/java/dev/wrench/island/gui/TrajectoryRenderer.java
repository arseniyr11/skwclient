package dev.wrench.island.gui;

import dev.wrench.island.module.Trajectory;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.VertexRendering;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;

import java.util.ArrayList;
import java.util.List;

/**
 * Draws a {@link Trajectory} inside the 3D world (not as a screen overlay), so it uses the real camera
 * matrices: bobbing, FOV effects and third person all line up. The path is a Catmull-Rom curve through the
 * simulated tick positions, the landing block gets its real outline shape and a filled face, and the impact
 * point gets a ring on the face. All coordinates sent to the buffers are relative to the camera.
 */
public final class TrajectoryRenderer {
    private static final int WHITE = 0xFFFFFF;
    private static final int RED = 0xFF3B30;
    private static final int SUBDIVISIONS = 6;
    private static final int RING_SEGMENTS = 28;
    private static final double RING_RADIUS = 0.13;
    private static final double FACE_LIFT = 0.003;

    private TrajectoryRenderer() {}

    public static void render(WorldRenderContext ctx, Trajectory t, Vec3d cam, boolean outlines, boolean faceFill, float lineWidth) {
        if (t == null || t.points().size() < 2) return;
        MatrixStack ms = ctx.matrices();
        VertexConsumerProvider vcp = ctx.consumers();
        int rgb = t.entityHit() ? RED : WHITE;
        int solid = 0xFF000000 | rgb;

        if (faceFill && t.side() != null && t.blockShape() != null && t.hitPos() != null) {
            VertexConsumer quads = vcp.getBuffer(RenderLayers.debugQuads());
            fillFace(quads, ms.peek(), cam, t, (0x55 << 24) | rgb);
        }

        VertexConsumer lines = vcp.getBuffer(RenderLayers.lines());
        MatrixStack.Entry e = ms.peek();

        List<Vec3d> path = smooth(t.points());
        for (int i = 1; i < path.size(); i++) line(lines, e, cam, path.get(i - 1), path.get(i), solid, lineWidth);

        if (outlines) {
            if (t.blockPos() != null && t.blockShape() != null) {
                BlockPos bp = t.blockPos();
                VertexRendering.drawOutline(ms, lines, t.blockShape(), bp.getX() - cam.x, bp.getY() - cam.y, bp.getZ() - cam.z,
                        solid, Math.max(1.5f, lineWidth * 0.8f));
            } else if (t.entityBox() != null) {
                Box b = t.entityBox();
                VertexRendering.drawOutline(ms, lines, VoxelShapes.cuboid(b), -cam.x, -cam.y, -cam.z,
                        solid, Math.max(1.5f, lineWidth * 0.8f));
            }
        }
        if (t.hitPos() != null) ring(lines, e, cam, t.hitPos(), t.side(), solid, lineWidth);
    }

    private static void vertex(VertexConsumer vc, MatrixStack.Entry e, Vec3d cam, Vec3d p, Vec3d dir, int argb, float width) {
        vc.vertex(e, (float) (p.x - cam.x), (float) (p.y - cam.y), (float) (p.z - cam.z))
                .color(argb)
                .normal(e, (float) dir.x, (float) dir.y, (float) dir.z)
                .lineWidth(width);
    }

    private static void line(VertexConsumer vc, MatrixStack.Entry e, Vec3d cam, Vec3d a, Vec3d b, int argb, float width) {
        Vec3d d = b.subtract(a);
        double len = d.length();
        if (len < 1.0e-6) return;
        Vec3d n = d.multiply(1.0 / len);
        vertex(vc, e, cam, a, n, argb, width);
        vertex(vc, e, cam, b, n, argb, width);
    }

    /** Smooth curve through the simulated points; the last point (the impact) is joined straight. */
    static List<Vec3d> smooth(List<Vec3d> pts) {
        int n = pts.size();
        if (n < 3) return pts;
        List<Vec3d> out = new ArrayList<>((n - 1) * SUBDIVISIONS + 1);
        out.add(pts.get(0));
        for (int i = 0; i < n - 1; i++) {
            Vec3d p0 = pts.get(Math.max(0, i - 1));
            Vec3d p1 = pts.get(i);
            Vec3d p2 = pts.get(i + 1);
            Vec3d p3 = pts.get(Math.min(n - 1, i + 2));
            for (int s = 1; s <= SUBDIVISIONS; s++) {
                double u = (double) s / SUBDIVISIONS;
                out.add(s == SUBDIVISIONS ? p2 : catmullRom(p0, p1, p2, p3, u));
            }
        }
        return out;
    }

    static Vec3d catmullRom(Vec3d p0, Vec3d p1, Vec3d p2, Vec3d p3, double t) {
        double t2 = t * t, t3 = t2 * t;
        return new Vec3d(
                0.5 * ((2 * p1.x) + (-p0.x + p2.x) * t + (2 * p0.x - 5 * p1.x + 4 * p2.x - p3.x) * t2 + (-p0.x + 3 * p1.x - 3 * p2.x + p3.x) * t3),
                0.5 * ((2 * p1.y) + (-p0.y + p2.y) * t + (2 * p0.y - 5 * p1.y + 4 * p2.y - p3.y) * t2 + (-p0.y + 3 * p1.y - 3 * p2.y + p3.y) * t3),
                0.5 * ((2 * p1.z) + (-p0.z + p2.z) * t + (2 * p0.z - 5 * p1.z + 4 * p2.z - p3.z) * t2 + (-p0.z + 3 * p1.z - 3 * p2.z + p3.z) * t3));
    }

    /** Circle lying on the hit face (or horizontal when there is no face), slightly lifted so it does not z-fight. */
    private static void ring(VertexConsumer vc, MatrixStack.Entry e, Vec3d cam, Vec3d center, Direction side, int argb, float width) {
        Vec3d normal = side == null ? new Vec3d(0, 1, 0) : new Vec3d(side.getOffsetX(), side.getOffsetY(), side.getOffsetZ());
        Vec3d u = Math.abs(normal.y) > 0.9 ? new Vec3d(1, 0, 0) : new Vec3d(0, 1, 0);
        Vec3d a = normal.crossProduct(u).normalize();
        Vec3d b = normal.crossProduct(a).normalize();
        Vec3d c = center.add(normal.multiply(FACE_LIFT));
        Vec3d prev = null;
        for (int i = 0; i <= RING_SEGMENTS; i++) {
            double ang = 2.0 * Math.PI * i / RING_SEGMENTS;
            Vec3d p = c.add(a.multiply(Math.cos(ang) * RING_RADIUS)).add(b.multiply(Math.sin(ang) * RING_RADIUS));
            if (prev != null) line(vc, e, cam, prev, p, argb, Math.max(1.5f, width * 0.8f));
            prev = p;
        }
    }

    /** Fills the face of the hit block part that contains the impact point, drawn from both sides. */
    private static void fillFace(VertexConsumer vc, MatrixStack.Entry e, Vec3d cam, Trajectory t, int argb) {
        BlockPos bp = t.blockPos();
        VoxelShape shape = t.blockShape();
        Direction side = t.side();
        Box face = null;
        for (Box part : shape.getBoundingBoxes()) {
            Box b = part.offset(bp);
            if (onFace(b, side, t.hitPos())) { face = b; break; }
        }
        if (face == null) face = shape.isEmpty() ? new Box(bp) : shape.getBoundingBox().offset(bp);

        Vec3d[] c = faceCorners(face, side);
        Vec3d lift = new Vec3d(side.getOffsetX(), side.getOffsetY(), side.getOffsetZ()).multiply(FACE_LIFT);
        for (int i = 0; i < 4; i++) c[i] = c[i].add(lift);
        for (int i = 0; i < 4; i++) quadVertex(vc, e, cam, c[i], argb);
        for (int i = 3; i >= 0; i--) quadVertex(vc, e, cam, c[i], argb);
    }

    private static void quadVertex(VertexConsumer vc, MatrixStack.Entry e, Vec3d cam, Vec3d p, int argb) {
        vc.vertex(e, (float) (p.x - cam.x), (float) (p.y - cam.y), (float) (p.z - cam.z)).color(argb);
    }

    private static boolean onFace(Box b, Direction side, Vec3d p) {
        final double eps = 1.0e-3;
        return switch (side) {
            case UP -> Math.abs(p.y - b.maxY) < eps && in(p.x, b.minX, b.maxX, eps) && in(p.z, b.minZ, b.maxZ, eps);
            case DOWN -> Math.abs(p.y - b.minY) < eps && in(p.x, b.minX, b.maxX, eps) && in(p.z, b.minZ, b.maxZ, eps);
            case NORTH -> Math.abs(p.z - b.minZ) < eps && in(p.x, b.minX, b.maxX, eps) && in(p.y, b.minY, b.maxY, eps);
            case SOUTH -> Math.abs(p.z - b.maxZ) < eps && in(p.x, b.minX, b.maxX, eps) && in(p.y, b.minY, b.maxY, eps);
            case WEST -> Math.abs(p.x - b.minX) < eps && in(p.y, b.minY, b.maxY, eps) && in(p.z, b.minZ, b.maxZ, eps);
            case EAST -> Math.abs(p.x - b.maxX) < eps && in(p.y, b.minY, b.maxY, eps) && in(p.z, b.minZ, b.maxZ, eps);
        };
    }

    private static boolean in(double v, double lo, double hi, double eps) { return v >= lo - eps && v <= hi + eps; }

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
}