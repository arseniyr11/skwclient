package dev.wrench.island.module;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.Random;

/**
 * Melee aura with human-like behaviour: smoothed, GCD-quantized rotation, jittered aim point,
 * randomized cooldown threshold, strict "crosshair must be on the target" gate before each hit.
 * Rotation here is the visible player rotation (not silent). Values are UNCALIBRATED against any anticheat.
 */
public final class KillAura extends Module {
    public final ModeSetting profile = add(new ModeSetting("Профиль", 2, "Свои", "Мягкий", "Средний", "Строгий"));
    public final BoolSetting reactionDelay = add(new BoolSetting("Задержка реакции", true));
    public final NumSetting missChance = add(new NumSetting("Промахи, %", 3, 0, 20, 1));
    public final BoolSetting sticky = add(new BoolSetting("Фиксировать цель", true));
    public final BoolSetting players = add(new BoolSetting("Игроки", true));
    public final BoolSetting hostiles = add(new BoolSetting("Враждебные", true));
    public final BoolSetting passives = add(new BoolSetting("Мирные и NPC", true));
    public final BoolSetting invisible = add(new BoolSetting("Невидимые", false));
    public final BoolSetting throughWalls = add(new BoolSetting("Сквозь стены", false));
    public final BoolSetting weaponOnly = add(new BoolSetting("Только оружие", false));
    public final BoolSetting rotate = add(new BoolSetting("Поворот к цели", true));
    public final NumSetting range = add(new NumSetting("Дистанция", 3.0, 2.0, 6.0, 0.1));
    public final NumSetting fov = add(new NumSetting("Угол обзора", 110, 30, 360, 5));
    public final NumSetting turnSpeed = add(new NumSetting("Скорость поворота", 28, 4, 120, 1));
    public final NumSetting cooldown = add(new NumSetting("Перезарядка", 0.95, 0.5, 1.0, 0.01));

    private final Random rng = new Random();
    private LivingEntity target;
    private Vec3d offset = Vec3d.ZERO;
    private int offsetTicks;
    private double threshold = 0.95;

    private LivingEntity lastTarget;
    private int reactionTicks;
    private int ticksSinceHit = 100;
    private float lastSy, lastSp;

    public KillAura() {
        super("Аура");
        profile.onChange(this::applyProfile);
    }

    /** Presets are UNCALIBRATED guesses about how strict a check set is; tune per server. */
    private void applyProfile() {
        switch (profile.get()) {
            case 1 -> preset(3.3, 180, 40, 0.90, 0, false);
            case 2 -> preset(3.0, 110, 24, 0.95, 3, true);
            case 3 -> preset(2.9, 90, 16, 1.00, 6, true);
            default -> { }
        }
    }

    private void preset(double reach, double fv, double speed, double cd, double miss, boolean react) {
        range.set(reach); fov.set(fv); turnSpeed.set(speed); cooldown.set(cd);
        missChance.set(miss); reactionDelay.set(react);
        threshold = cd;
    }

    public boolean hasTarget() { return isEnabled() && target != null; }

    @Override protected void onEnable() {
        threshold = cooldown.get();
        ticksSinceHit = 100;
    }

    @Override protected void onDisable() {
        target = null;
        lastTarget = null;
        reactionTicks = 0;
        lastSy = 0;
        lastSp = 0;
    }

    @Override
    public void onTick(MinecraftClient mc) {
        target = null;
        if (ticksSinceHit < 100) ticksSinceHit++;
        ClientPlayerEntity p = mc.player;
        if (mc.currentScreen != null || p.isSpectator() || !p.isAlive() || p.isUsingItem()) return;
        if (weaponOnly.get() && !holdingWeapon(p)) return;

        target = pickTarget(mc, p);
        if (target == null) { lastTarget = null; lastSy = 0; lastSp = 0; return; }
        if (target != lastTarget) {
            lastTarget = target;
            reactionTicks = reactionDelay.get() ? 3 + rng.nextInt(6) : 0;
        }
        if (reactionTicks > 0) { reactionTicks--; return; }

        Vec3d eye = p.getEyePos();
        if (rotate.get()) aim(mc, p, target, eye);
        if (ticksSinceHit < 3) return;
        if (p.getAttackCooldownProgress(0.5f) < threshold) return;
        if (rotate.get() && !crosshairOn(p, target)) return;

        if (missChance.get() > 0 && rng.nextDouble() * 100.0 < missChance.get()) {
            p.swingHand(Hand.MAIN_HAND);
            ticksSinceHit = 0;
            threshold = Math.min(1.0, cooldown.get() + rng.nextDouble() * 0.05);
            return;
        }
        mc.interactionManager.attackEntity(p, target);
        p.swingHand(Hand.MAIN_HAND);
        ticksSinceHit = 0;
        threshold = Math.min(1.0, cooldown.get() + rng.nextDouble() * 0.05);
    }

    private boolean holdingWeapon(ClientPlayerEntity p) {
        ItemStack s = p.getMainHandStack();
        return s.isIn(ItemTags.SWORDS) || s.isIn(ItemTags.AXES);
    }

    private boolean accept(MinecraftClient mc, ClientPlayerEntity p, Entity e, Vec3d eye) {
        if (!Targets.valid(mc, e, players.get(), hostiles.get(), passives.get(), invisible.get())) return false;
        LivingEntity le = (LivingEntity) e;
        if (eye.distanceTo(Targets.closestPoint(le.getBoundingBox(), eye)) > range.get()) return false;
        if (!throughWalls.get() && !p.canSee(le)) return false;
        return inFov(p, le, eye);
    }

    /** Sticky mode keeps the current target while it stays valid, so the aura never flicks between targets. */
    private LivingEntity pickTarget(MinecraftClient mc, ClientPlayerEntity p) {
        Vec3d eye = p.getEyePos();
        if (sticky.get() && lastTarget != null && accept(mc, p, lastTarget, eye)) return lastTarget;
        LivingEntity best = null;
        double bestD = Double.MAX_VALUE;
        for (Entity e : mc.world.getEntities()) {
            if (!accept(mc, p, e, eye)) continue;
            LivingEntity le = (LivingEntity) e;
            double d = eye.distanceTo(Targets.closestPoint(le.getBoundingBox(), eye));
            if (d < bestD) { best = le; bestD = d; }
        }
        return best;
    }

    private boolean inFov(ClientPlayerEntity p, LivingEntity le, Vec3d eye) {
        if (fov.get() >= 360) return true;
        Vec3d to = le.getBoundingBox().getCenter().subtract(eye).normalize();
        double dot = MathHelper.clamp(p.getRotationVector().dotProduct(to), -1.0, 1.0);
        return Math.toDegrees(Math.acos(dot)) <= fov.get() / 2.0;
    }

    private void aim(MinecraftClient mc, ClientPlayerEntity p, LivingEntity t, Vec3d eye) {
        Box b = t.getBoundingBox();
        if (--offsetTicks <= 0) {
            double w = b.getLengthX() * 0.2;
            offset = new Vec3d((rng.nextDouble() - 0.5) * w,
                    (rng.nextDouble() - 0.5) * b.getLengthY() * 0.2,
                    (rng.nextDouble() - 0.5) * w);
            offsetTicks = 8 + rng.nextInt(10);
        }
        Vec3d c = b.getCenter();
        double y = MathHelper.clamp(eye.y, b.minY + b.getLengthY() * 0.25, b.maxY - b.getLengthY() * 0.15);
        Vec3d aim = new Vec3d(c.x, y, c.z).add(offset);

        double dx = aim.x - eye.x, dy = aim.y - eye.y, dz = aim.z - eye.z;
        double flat = Math.sqrt(dx * dx + dz * dz);
        float wantYaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        float wantPitch = (float) -Math.toDegrees(Math.atan2(dy, flat));

        float dYaw = MathHelper.wrapDegrees(wantYaw - p.getYaw());
        float dPitch = wantPitch - p.getPitch();
        float max = (float) (turnSpeed.get() * (0.75 + rng.nextDouble() * 0.25));
        float sy = MathHelper.clamp(dYaw * 0.55f, -max, max);
        float sp = MathHelper.clamp(dPitch * 0.55f, -max * 0.6f, max * 0.6f);

        float accel = (float) Math.max(3.0, turnSpeed.get() * 0.5);
        sy = lastSy + MathHelper.clamp(sy - lastSy, -accel, accel);
        sp = lastSp + MathHelper.clamp(sp - lastSp, -accel * 0.6f, accel * 0.6f);
        float g = gcdStep(mc);
        sy = Math.round(sy / g) * g;
        sp = Math.round(sp / g) * g;
        lastSy = sy;
        lastSp = sp;
        p.setYaw(p.getYaw() + sy);
        p.setPitch(MathHelper.clamp(p.getPitch() + sp, -90f, 90f));
    }

    /** Smallest rotation step a real mouse can produce at the current sensitivity. */
    private static float gcdStep(MinecraftClient mc) {
        double f = mc.options.getMouseSensitivity().getValue() * 0.6 + 0.2;
        return (float) (f * f * f * 8.0 * 0.15);
    }

    private boolean crosshairOn(ClientPlayerEntity p, LivingEntity t) {
        Vec3d eye = p.getEyePos();
        Vec3d end = eye.add(p.getRotationVector().multiply(range.get()));
        return t.getBoundingBox().expand(t.getTargetingMargin()).raycast(eye, end).isPresent();
    }
}
