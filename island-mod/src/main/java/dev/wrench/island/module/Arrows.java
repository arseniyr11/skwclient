package dev.wrench.island.module;

import dev.wrench.island.IslandMod;
import dev.wrench.island.gui.TrajectoryRenderer;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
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
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.RaycastContext;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Landing preview for bow, crossbow, trident, ender pearl and other thrown items. Physics per tick: move by the
 * velocity, multiply it by the drag of the medium, subtract the item's gravity. Random divergence is not
 * simulated. Entities are extrapolated with their measured per-tick velocity.
 * Drawn inside the 3D world (see TrajectoryRenderer), so it is hidden by blocks like any world object.
 */
public final class Arrows extends Module {
    private static final double CROSSBOW_SPEED = 3.15;
    private static final double MAX_ENTITY_DISTANCE = 160.0;

    public final BoolSetting predictMovers = add(new BoolSetting("Учитывать движение", true));
    public final BoolSetting hitboxes = add(new BoolSetting("Хитбоксы", true));
    public final BoolSetting faceFill = add(new BoolSetting("Заливка грани", true));
    public final BoolSetting players = add(new BoolSetting("Игроки", true));
    public final BoolSetting hostiles = add(new BoolSetting("Враждебные", true));
    public final BoolSetting passives = add(new BoolSetting("Мирные и NPC", true));
    public final NumSetting maxTicks = add(new NumSetting("Дальность прогноза", 120, 20, 200, 10));
    public final BoolSetting thrown = add(new BoolSetting("Жемчуг и бросаемые", true));
    public final NumSetting lineWidth = add(new NumSetting("Толщина линии", 2.5, 1.0, 8.0, 0.5));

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

    /** Launch parameters of one projectile kind. Speed in blocks per tick; drag and gravity per tick. */
    private record Shot(double speed, double gravity, double drag, double waterDrag, double pitchOffset, double margin) {}

    /** Called every frame from the world render event, before translucent terrain. */
    public void renderWorld(WorldRenderContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!isEnabled() || mc.player == null || mc.world == null || mc.options.hudHidden) return;
        try {
            ClientPlayerEntity p = mc.player;
            Shot shot = shotFor(p);
            if (shot == null) return;
            float td = mc.getRenderTickCounter().getTickProgress(false);
            Trajectory t = simulate(mc, p, shot, p.getCameraPosVec(td), p.getYaw(td), p.getPitch(td));
            TrajectoryRenderer.render(ctx, t, mc.gameRenderer.getCamera().getCameraPos(), hitboxes.get(), faceFill.get(),
                    (float) lineWidth.get());
        } catch (Throwable t) {
            IslandMod.LOG.error("Arrows overlay failed and was disabled", t);
            setEnabled(false);
        }
    }

    /** What the player would launch right now, or null when nothing that flies is ready. */
    private Shot shotFor(ClientPlayerEntity p) {
        if (p.isUsingItem()) {
            ItemStack use = p.getActiveItem();
            if (use.isOf(Items.BOW)) {
                float pull = BowItem.getPullProgress(p.getItemUseTime());
                return pull < 0.1f ? null : new Shot(pull * 3.0, 0.05, 0.99, 0.6, 0.0, 0.3);
            }
            if (use.isOf(Items.TRIDENT)) {
                // a trident is thrown after 10 ticks of charge; a riptide trident launches the player instead
                if (p.getItemUseTime() < 10 || EnchantmentHelper.getTridentSpinAttackStrength(use, p) > 0.0f) return null;
                return new Shot(2.5, 0.05, 0.99, 0.99, 0.0, 0.3);
            }
        }
        for (ItemStack s : new ItemStack[] {p.getMainHandStack(), p.getOffHandStack()}) {
            if (isChargedCrossbow(s)) return new Shot(CROSSBOW_SPEED, 0.05, 0.99, 0.6, 0.0, 0.3);
            if (!thrown.get()) continue;
            if (s.isOf(Items.ENDER_PEARL) || s.isOf(Items.SNOWBALL) || s.isOf(Items.EGG))
                return new Shot(1.5, 0.03, 0.99, 0.8, 0.0, 0.2);
            if (s.isOf(Items.SPLASH_POTION) || s.isOf(Items.LINGERING_POTION))
                return new Shot(0.5, 0.05, 0.99, 0.8, -20.0, 0.2);
            if (s.isOf(Items.EXPERIENCE_BOTTLE)) return new Shot(0.7, 0.07, 0.99, 0.8, -20.0, 0.2);
        }
        return null;
    }

    private static boolean isChargedCrossbow(ItemStack s) {
        return s.isOf(Items.CROSSBOW) && CrossbowItem.isCharged(s);
    }

    private Trajectory simulate(MinecraftClient mc, ClientPlayerEntity p, Shot shot, Vec3d eye, float yaw, float pitch) {
        ClientWorld w = mc.world;
        double yr = Math.toRadians(yaw), pr = Math.toRadians(pitch), po = Math.toRadians(pitch + shot.pitchOffset());
        Vec3d dir = new Vec3d(-Math.sin(yr) * Math.cos(pr), -Math.sin(po), Math.cos(yr) * Math.cos(pr)).normalize();
        Vec3d pv = p.getVelocity();
        Vec3d vel = dir.multiply(shot.speed()).add(pv.x, p.isOnGround() ? 0.0 : pv.y, pv.z);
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

            // COLLIDER, like the projectile itself: grass, flowers and similar blocks do not stop it
            BlockHitResult bhr = w.raycast(new RaycastContext(pos, next,
                    RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, p));
            boolean blockHit = bhr.getType() != HitResult.Type.MISS;
            double blockDist = blockHit ? pos.distanceTo(bhr.getPos()) : Double.MAX_VALUE;

            int hit = -1;
            double hitDist = Double.MAX_VALUE;
            Vec3d hitPoint = null;
            Box hitBox = null;
            for (int k = 0; k < boxes.size(); k++) {
                Box moved = boxes.get(k).offset(vels.get(k).multiply(i + 1));
                Optional<Vec3d> r = moved.expand(shot.margin()).raycast(pos, next);
                if (r.isEmpty()) continue;
                double d = pos.distanceTo(r.get());
                if (d < hitDist) { hitDist = d; hit = k; hitPoint = r.get(); hitBox = moved; }
            }

            if (hit >= 0 && hitDist <= blockDist) {
                points.add(hitPoint);
                return new Trajectory(points, true, hitPoint, null, null, null, hitBox);
            }
            if (blockHit) {
                points.add(bhr.getPos());
                return blockResult(w, bhr, points);
            }

            points.add(next);
            pos = next;
            boolean inWater = w.getFluidState(BlockPos.ofFloored(pos)).isIn(FluidTags.WATER);
            vel = vel.multiply(inWater ? shot.waterDrag() : shot.drag()).add(0.0, -shot.gravity(), 0.0);
            if (pos.y < w.getBottomY() - 8) break;
        }
        return new Trajectory(points, false, null, null, null, null, null);
    }

    private static Trajectory blockResult(ClientWorld w, BlockHitResult bhr, List<Vec3d> points) {
        BlockPos bp = bhr.getBlockPos();
        BlockState st = w.getBlockState(bp);
        VoxelShape shape = st.getOutlineShape(w, bp);
        if (shape.isEmpty()) shape = VoxelShapes.fullCube();
        return new Trajectory(points, false, bhr.getPos(), bhr.getSide(), bp, shape, null);
    }
}
