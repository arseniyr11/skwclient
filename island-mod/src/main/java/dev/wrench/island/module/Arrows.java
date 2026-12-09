package dev.wrench.island.module;

import dev.wrench.island.IslandMod;
import dev.wrench.island.gui.TrajectoryRenderer;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.Camera;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.BowItem;
import net.minecraft.item.CrossbowItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.RaycastContext;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Arrow landing preview for bows and charged crossbows. Physics (vanilla arrow): per tick move by velocity,
 * multiply by 0.99 (0.6 in water), subtract 0.05 from vertical speed. Bow divergence is random in vanilla and
 * is not simulated. Entities are extrapolated with their measured per-tick velocity.
 * Drawn as a 2D overlay projected from the camera, so it is not hidden by walls.
 */
public final class Arrows extends Module {
    private static final double ARROW_MARGIN = 0.3;
    private static final double CROSSBOW_SPEED = 3.15;
    private static final double MAX_ENTITY_DISTANCE = 160.0;

    public final BoolSetting predictMovers = add(new BoolSetting("Учитывать движение", true));
    public final BoolSetting hitboxes = add(new BoolSetting("Хитбоксы", true));
    public final BoolSetting faceFill = add(new BoolSetting("Заливка грани", true));
    public final BoolSetting players = add(new BoolSetting("Игроки", true));
    public final BoolSetting hostiles = add(new BoolSetting("Враждебные", true));
    public final BoolSetting passives = add(new BoolSetting("Мирные и NPC", true));
    public final NumSetting maxTicks = add(new NumSetting("Дальность прогноза", 120, 20, 200, 10));
    public final NumSetting fovScale = add(new NumSetting("Масштаб обзора", 1.0, 0.7, 1.3, 0.01));

    private Map<Integer, Vec3d> lastPos = new HashMap<>();
    private Map<Integer, Vec3d> velocity = new HashMap<>();

    public Arrows() { super("Траектория"); }

    @Override protected void onDisable() {
        lastPos = new HashMap<>();
        velocity = new HashMap<>();
    }

    @Override public void onNoWorld(MinecraftClient mc) { onDisable(); }

    /** Measures per-tick entity movement so running targets can be led. */
    @Override
    public void onTick(MinecraftClient mc) {
        Map<Integer, Vec3d> newPos = new HashMap<>();
        Map<Integer, Vec3d> newVel = new HashMap<>();
        for (Entity e : mc.world.getEntities()) {
            if (!(e instanceof LivingEntity)) continue;
            int id = e.getId();
            Vec3d now = e.getEntityPos();
            Vec3d old = lastPos.get(id);
            Vec3d v = old == null ? Vec3d.ZERO : now.subtract(old);
            if (v.lengthSquared() > 2.25) v = Vec3d.ZERO; // teleport or respawn, not a real velocity
            Vec3d prevV = velocity.get(id);
            if (prevV != null) v = prevV.multiply(0.5).add(v.multiply(0.5));
            newPos.put(id, now);
            newVel.put(id, v);
        }
        lastPos = newPos;
        velocity = newVel;
    }

    /** Called from the HUD callback every frame. */
    public void render(MinecraftClient mc, DrawContext ctx) {
        if (!isEnabled() || mc.player == null || mc.world == null || mc.options.hudHidden) return;
        try {
            ClientPlayerEntity p = mc.player;
            double speed = shotSpeed(p);
            if (speed <= 0.0) return;
            Camera cam = mc.gameRenderer.getCamera();
            boolean firstPerson = !cam.isThirdPerson();
            Vec3d eye = firstPerson ? cam.getCameraPos() : p.getEyePos();
            float yaw = firstPerson ? cam.getYaw() : p.getYaw();
            float pitch = firstPerson ? cam.getPitch() : p.getPitch();

            Trajectory t = simulate(mc, p, speed, eye, yaw, pitch);
            double fov = mc.options.getFov().getValue() * bowZoom(p) * fovScale.get();
            TrajectoryRenderer.render(mc, ctx, t, cam.getCameraPos(), cam.getYaw(), cam.getPitch(), fov,
                    hitboxes.get(), faceFill.get());
        } catch (Throwable t) {
            IslandMod.LOG.error("Arrows overlay failed and was disabled", t);
            setEnabled(false);
        }
    }

    /** Arrow launch speed in blocks per tick, or 0 when nothing that fires arrows is ready. */
    private static double shotSpeed(ClientPlayerEntity p) {
        if (p.isUsingItem() && p.getActiveItem().isOf(Items.BOW)) {
            float pull = BowItem.getPullProgress(p.getItemUseTime());
            return pull < 0.1f ? 0.0 : pull * 3.0;
        }
        if (isChargedCrossbow(p.getMainHandStack()) || isChargedCrossbow(p.getOffHandStack())) return CROSSBOW_SPEED;
        return 0.0;
    }

    private static boolean isChargedCrossbow(ItemStack s) {
        return s.isOf(Items.CROSSBOW) && CrossbowItem.isCharged(s);
    }

    /** Field-of-view shrink while drawing a bow (vanilla: up to 15 percent). */
    private static double bowZoom(ClientPlayerEntity p) {
        if (!p.isUsingItem() || !p.getActiveItem().isOf(Items.BOW)) return 1.0;
        double t = p.getItemUseTime() / 20.0;
        double g = t > 1.0 ? 1.0 : t * t;
        return 1.0 - g * 0.15;
    }

    private Trajectory simulate(MinecraftClient mc, ClientPlayerEntity p, double speed, Vec3d eye, float yaw, float pitch) {
        ClientWorld w = mc.world;
        Vec3d pv = p.getVelocity();
        Vec3d vel = Vec3d.fromPolar(pitch, yaw).multiply(speed).add(pv.x, p.isOnGround() ? 0.0 : pv.y, pv.z);
        Vec3d pos = eye.subtract(0.0, 0.1, 0.0);

        List<Box> boxes = new ArrayList<>();
        List<Vec3d> vels = new ArrayList<>();
        for (Entity e : w.getEntities()) {
            if (!Targets.valid(mc, e, players.get(), hostiles.get(), passives.get(), true)) continue;
            if (e.getEntityPos().distanceTo(eye) > MAX_ENTITY_DISTANCE) continue;
            boxes.add(e.getBoundingBox());
            vels.add(predictMovers.get() ? velocity.getOrDefault(e.getId(), Vec3d.ZERO) : Vec3d.ZERO);
        }

        List<Vec3d> points = new ArrayList<>();
        points.add(pos);
        int limit = (int) maxTicks.get();
        for (int i = 0; i < limit; i++) {
            Vec3d next = pos.add(vel);

            BlockHitResult bhr = w.raycast(new RaycastContext(pos, next,
                    RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, p));
            boolean blockHit = bhr.getType() != HitResult.Type.MISS;
            double blockDist = blockHit ? pos.distanceTo(bhr.getPos()) : Double.MAX_VALUE;

            int hit = -1;
            double hitDist = Double.MAX_VALUE;
            Vec3d hitPoint = null;
            Box hitBox = null;
            for (int k = 0; k < boxes.size(); k++) {
                Box moved = boxes.get(k).offset(vels.get(k).multiply(i + 1));
                Optional<Vec3d> r = moved.expand(ARROW_MARGIN).raycast(pos, next);
                if (r.isEmpty()) continue;
                double d = pos.distanceTo(r.get());
                if (d < hitDist) { hitDist = d; hit = k; hitPoint = r.get(); hitBox = moved; }
            }

            if (hit >= 0 && hitDist <= blockDist) {
                points.add(hitPoint);
                return new Trajectory(points, true, hitPoint, null, List.of(hitBox), null);
            }
            if (blockHit) {
                points.add(bhr.getPos());
                return blockResult(w, p, bhr, points);
            }

            points.add(next);
            pos = next;
            boolean inWater = w.getFluidState(BlockPos.ofFloored(pos)).isIn(FluidTags.WATER);
            vel = vel.multiply(inWater ? 0.6 : 0.99).add(0.0, -0.05, 0.0);
            if (pos.y < w.getBottomY() - 8) break;
        }
        return new Trajectory(points, false, null, null, List.of(), null);
    }

    private static Trajectory blockResult(ClientWorld w, ClientPlayerEntity p, BlockHitResult bhr, List<Vec3d> points) {
        BlockPos bp = bhr.getBlockPos();
        BlockState st = w.getBlockState(bp);
        VoxelShape shape = st.getOutlineShape(w, bp);
        List<Box> out = new ArrayList<>();
        Box face;
        if (shape.isEmpty()) {
            face = new Box(bp);
            out.add(face);
        } else {
            for (Box b : shape.getBoundingBoxes()) {
                if (out.size() >= 12) break;
                out.add(b.offset(bp));
            }
            face = shape.getBoundingBox().offset(bp);
        }
        return new Trajectory(points, false, bhr.getPos(), bhr.getSide(), out, face);
    }
}
