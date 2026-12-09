package dev.wrench.island.gui;

import net.minecraft.util.math.Vec3d;

/**
 * Pure perspective projection from world space to GUI pixels. Camera space is x = right, y = up, z = forward.
 * Uses the vertical field of view, like the game does. Minecraft convention: yaw 0 looks along +Z,
 * positive pitch looks down.
 */
public final class Projector {
    public static final double NEAR = 0.05;

    private final Vec3d origin, forward, right, up;
    private final double focal, aspect;
    private final int width, height;

    public Projector(Vec3d origin, float yawDeg, float pitchDeg, double fovYDeg, int width, int height) {
        this.origin = origin;
        this.forward = Vec3d.fromPolar(pitchDeg, yawDeg);
        this.right = Vec3d.fromPolar(0.0f, yawDeg + 90.0f);
        this.up = right.crossProduct(forward);
        this.focal = 1.0 / Math.tan(Math.toRadians(fovYDeg) / 2.0);
        this.width = width;
        this.height = height;
        this.aspect = (double) width / (double) height;
    }

    public Vec3d toCamera(Vec3d world) {
        Vec3d d = world.subtract(origin);
        return new Vec3d(d.dotProduct(right), d.dotProduct(up), d.dotProduct(forward));
    }

    public double screenX(Vec3d cam) { return (cam.x / cam.z * focal / aspect + 1.0) * 0.5 * width; }

    public double screenY(Vec3d cam) { return (1.0 - cam.y / cam.z * focal) * 0.5 * height; }

    public int width() { return width; }

    public int height() { return height; }

    /** Clips a camera-space segment to depth >= NEAR. Returns null when it lies fully behind the camera. */
    public static Vec3d[] clipNear(Vec3d a, Vec3d b) {
        if (a.z < NEAR && b.z < NEAR) return null;
        if (a.z >= NEAR && b.z >= NEAR) return new Vec3d[] {a, b};
        double t = (NEAR - a.z) / (b.z - a.z);
        Vec3d m = a.add(b.subtract(a).multiply(t));
        return a.z < NEAR ? new Vec3d[] {m, b} : new Vec3d[] {a, m};
    }
}
