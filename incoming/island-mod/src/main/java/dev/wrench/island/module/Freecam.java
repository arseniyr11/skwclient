package dev.wrench.island.module;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.input.Input;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

import java.util.Optional;

/**
 * Detaches the camera from the player. The player's own input is replaced by an empty Input so the
 * body stands still; mouse look still rotates the player (and the camera follows that rotation).
 */
public final class Freecam extends Module {
    public final NumSetting speed = add(new NumSetting("Скорость", 0.8, 0.1, 5.0, 0.1));
    public final BoolSetting interact = add(new BoolSetting("Взаимодействие", true));
    public final BoolSetting limitReach = add(new BoolSetting("Ограничить дистанцию", true));
    public final NumSetting entityReach = add(new NumSetting("Дистанция до сущностей", 3.0, 1.0, 64.0, 0.5));
    public final NumSetting blockReach = add(new NumSetting("Дистанция до блоков", 4.5, 1.0, 64.0, 0.5));

    private static volatile boolean active;
    private static Vec3d prev = Vec3d.ZERO, cur = Vec3d.ZERO;
    private Input savedInput;

    public Freecam() { super("Фрикам"); }

    public static boolean active() { return active; }

    public static Vec3d lerped(float tickDelta) { return prev.lerp(cur, tickDelta); }

    @Override
    protected void onEnable() {
        MinecraftClient mc = MinecraftClient.getInstance();
        ClientPlayerEntity p = mc.player;
        if (p == null) { mc.execute(() -> setEnabled(false)); return; }
        cur = prev = mc.gameRenderer.getCamera().getCameraPos();
        savedInput = p.input;
        p.input = new Input();
        active = true;
    }

    @Override
    protected void onDisable() {
        active = false;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player != null && savedInput != null) mc.player.input = savedInput;
        savedInput = null;
    }

    /**
     * Runs at the start of every client tick, before vanilla input handling. Replaces the vanilla crosshair
     * target with a ray cast from the camera, so left click attacks / breaks and right click uses what the
     * camera is pointing at. The server still validates distance from the REAL player body: with
     * "Ограничить дистанцию" on, only hits the server's own reach check will accept are allowed through.
     */
    public void beforeTick(MinecraftClient mc) {
        if (!active || !interact.get()) return;
        ClientPlayerEntity p = mc.player;
        ClientWorld w = mc.world;
        if (p == null || w == null || mc.currentScreen != null) return;

        Vec3d from = cur;
        Vec3d dir = p.getRotationVector();
        Vec3d eye = p.getEyePos();

        BlockHitResult bhr = w.raycast(new RaycastContext(from, from.add(dir.multiply(blockReach.get())),
                RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, p));
        boolean blockHit = bhr.getType() != HitResult.Type.MISS;
        double blockDist = blockHit ? from.distanceTo(bhr.getPos()) : Double.MAX_VALUE;
        if (blockHit && limitReach.get() && eye.distanceTo(bhr.getPos()) > p.getBlockInteractionRange()) blockHit = false;

        Vec3d eEnd = from.add(dir.multiply(entityReach.get()));
        Entity best = null;
        Vec3d bestPos = null;
        double bestDist = Double.MAX_VALUE;
        for (Entity e : w.getEntities()) {
            if (e == p || e.isSpectator() || !e.canHit()) continue;
            Box box = e.getBoundingBox().expand(e.getTargetingMargin());
            Optional<Vec3d> r = box.raycast(from, eEnd);
            if (r.isEmpty()) continue;
            double d = from.distanceTo(r.get());
            if (d < bestDist) { bestDist = d; best = e; bestPos = r.get(); }
        }
        if (best != null && limitReach.get()
                && eye.distanceTo(Targets.closestPoint(best.getBoundingBox(), eye)) > p.getEntityInteractionRange()) {
            best = null;
        }

        if (best != null && bestDist <= blockDist) {
            mc.crosshairTarget = new EntityHitResult(best, bestPos);
        } else if (blockHit) {
            mc.crosshairTarget = bhr;
        } else {
            mc.crosshairTarget = BlockHitResult.createMissed(from, Direction.getFacing(dir.x, dir.y, dir.z), BlockPos.ofFloored(from));
        }
    }

    @Override
    public void onNoWorld(MinecraftClient mc) {
        setEnabled(false);
    }

    @Override
    public void onTick(MinecraftClient mc) {
        ClientPlayerEntity p = mc.player;
        if (p.input != savedInput && !(p.input.getClass() == Input.class)) {
            // another system replaced the input (respawn / new player object): re-take it
            savedInput = p.input;
            p.input = new Input();
        }
        prev = cur;
        var o = mc.options;
        double f = (o.forwardKey.isPressed() ? 1 : 0) - (o.backKey.isPressed() ? 1 : 0);
        double s = (o.rightKey.isPressed() ? 1 : 0) - (o.leftKey.isPressed() ? 1 : 0);
        double u = (o.jumpKey.isPressed() ? 1 : 0) - (o.sneakKey.isPressed() ? 1 : 0);

        Vec3d fwd = Vec3d.fromPolar(p.getPitch(), p.getYaw());
        Vec3d right = Vec3d.fromPolar(0f, p.getYaw() + 90f);
        Vec3d move = fwd.multiply(f).add(right.multiply(s)).add(0, u, 0);
        if (move.lengthSquared() > 1.0e-6) {
            double v = speed.get() * (o.sprintKey.isPressed() ? 2.0 : 1.0);
            cur = cur.add(move.normalize().multiply(v));
        }
    }
}
