package dev.wrench.island.module;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.Random;

/**
 * Gently pulls the crosshair toward the target that is closest to where you already look. It never attacks.
 * Rotation is the visible player rotation, smoothed and quantized to mouse steps. Values are UNCALIBRATED.
 */
public final class AimAssist extends Module {
    public final BoolSetting onlyAttack = add(new BoolSetting("Только при ЛКМ", true));
    public final BoolSetting weaponOnly = add(new BoolSetting("Только оружие", false));
    public final BoolSetting players = add(new BoolSetting("Игроки", true));
    public final BoolSetting hostiles = add(new BoolSetting("Враждебные", true));
    public final BoolSetting passives = add(new BoolSetting("Мирные и NPC", false));
    public final BoolSetting invisible = add(new BoolSetting("Невидимые", false));
    public final BoolSetting ignoreTeam = add(new BoolSetting("Не трогать союзников", true));
    public final BoolSetting throughWalls = add(new BoolSetting("Сквозь стены", false));
    public final BoolSetting sticky = add(new BoolSetting("Фиксировать цель", true));
    public final BoolSetting vertical = add(new BoolSetting("Наводить по вертикали", true));
    public final BoolSetting stopOnHitbox = add(new BoolSetting("Стоп на хитбоксе", true));
    public final BoolSetting jitter = add(new BoolSetting("Дрожание точки", true));
    public final ModeSetting point = add(new ModeSetting("Точка", 0, "Грудь", "Голова", "Ближайшая"));
    public final NumSetting range = add(new NumSetting("Дистанция", 4.5, 2.0, 8.0, 0.1));
    public final NumSetting fov = add(new NumSetting("Угол обзора", 90, 10, 360, 5));
    public final NumSetting speed = add(new NumSetting("Скорость", 12, 1, 60, 1));

    private final KillAura killAura;
    private final Random rng = new Random();
    private LivingEntity locked;
    private Vec3d offset = Vec3d.ZERO;
    private int offsetTicks;
    private float lastSy, lastSp;

    AimAssist(KillAura killAura) {
        super("Аим-ассист");
        this.killAura = killAura;
    }

    @Override protected void onDisable() { drop(); }

    @Override public void onNoWorld(MinecraftClient mc) { drop(); }

    private void drop() {
        locked = null;
        lastSy = 0;
        lastSp = 0;
    }

    @Override
    public void onTick(MinecraftClient mc) {
        ClientPlayerEntity p = mc.player;
        if (Freecam.active() || mc.currentScreen != null || p.isSpectator() || !p.isAlive() || p.isUsingItem()
                || killAura.hasTarget()) { drop(); return; }
        if (onlyAttack.get() && !mc.options.attackKey.isPressed()) { drop(); return; }
        if (weaponOnly.get() && !holdingWeapon(p)) { drop(); return; }

        Vec3d eye = p.getEyePos();
        LivingEntity t = pick(mc, p, eye);
        locked = t;
        if (t == null) { lastSy = 0; lastSp = 0; return; }
        aim(mc, p, t, eye);
    }

    private static boolean holdingWeapon(ClientPlayerEntity p) {
        ItemStack s = p.getMainHandStack();
        return s.isIn(ItemTags.SWORDS) || s.isIn(ItemTags.AXES);
    }

    private double angleTo(ClientPlayerEntity p, Vec3d eye, Vec3d to) {
        Vec3d dir = to.subtract(eye).normalize();
        double dot = MathHelper.clamp(p.getRotationVector().dotProduct(dir), -1.0, 1.0);
        return Math.toDegrees(Math.acos(dot));
    }

    private boolean accept(MinecraftClient mc, ClientPlayerEntity p, Entity e, Vec3d eye) {
        if (!Targets.valid(mc, e, players.get(), hostiles.get(), passives.get(), invisible.get())) return false;
        if (ignoreTeam.get() && p.isTeammate(e)) return false;
        Box b = e.getBoundingBox();
        if (eye.distanceTo(Targets.closestPoint(b, eye)) > range.get()) return false;
        if (!throughWalls.get() && !p.canSee(e)) return false;
        return fov.get() >= 360 || angleTo(p, eye, b.getCenter()) <= fov.get() / 2.0;
    }

    /** Sticky mode keeps the current target while valid; otherwise the target nearest to the crosshair wins. */
    private LivingEntity pick(MinecraftClient mc, ClientPlayerEntity p, Vec3d eye) {
        if (sticky.get() && locked != null && accept(mc, p, locked, eye)) return locked;
        LivingEntity best = null;
        double bestA = Double.MAX_VALUE;
        for (Entity e : mc.world.getEntities()) {
            if (!(e instanceof LivingEntity le) || !accept(mc, p, e, eye)) continue;
            double a = angleTo(p, eye, le.getBoundingBox().getCenter());
            if (a < bestA) { best = le; bestA = a; }
        }
        return best;
    }

    private Vec3d aimPoint(LivingEntity t, Vec3d eye) {
        Box b = t.getBoundingBox();
        Vec3d c = b.getCenter();
        double y = switch (point.get()) {
            case 1 -> b.maxY - b.getLengthY() * 0.1;
            case 2 -> MathHelper.clamp(eye.y, b.minY + b.getLengthY() * 0.2, b.maxY - b.getLengthY() * 0.1);
            default -> b.minY + b.getLengthY() * 0.7;
        };
        return new Vec3d(c.x, y, c.z).add(jitter.get() ? offset : Vec3d.ZERO);
    }

    private void aim(MinecraftClient mc, ClientPlayerEntity p, LivingEntity t, Vec3d eye) {
        if (stopOnHitbox.get()) {
            Vec3d end = eye.add(p.getRotationVector().multiply(range.get()));
            if (t.getBoundingBox().expand(t.getTargetingMargin()).raycast(eye, end).isPresent()) {
                lastSy = 0;
                lastSp = 0;
                return;
            }
        }
        if (--offsetTicks <= 0) {
            Box b = t.getBoundingBox();
            double w = b.getLengthX() * 0.2;
            offset = new Vec3d((rng.nextDouble() - 0.5) * w, (rng.nextDouble() - 0.5) * b.getLengthY() * 0.15, (rng.nextDouble() - 0.5) * w);
            offsetTicks = 8 + rng.nextInt(10);
        }
        Vec3d a = aimPoint(t, eye);
        double dx = a.x - eye.x, dy = a.y - eye.y, dz = a.z - eye.z;
        double flat = Math.sqrt(dx * dx + dz * dz);
        float wantYaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        float wantPitch = (float) -Math.toDegrees(Math.atan2(dy, flat));

        float dYaw = MathHelper.wrapDegrees(wantYaw - p.getYaw());
        float dPitch = wantPitch - p.getPitch();
        float max = (float) (speed.get() * (0.8 + rng.nextDouble() * 0.2));
        float sy = MathHelper.clamp(dYaw * 0.4f, -max, max);
        float sp = vertical.get() ? MathHelper.clamp(dPitch * 0.4f, -max * 0.7f, max * 0.7f) : 0f;

        float accel = (float) Math.max(2.0, speed.get() * 0.6);
        sy = lastSy + MathHelper.clamp(sy - lastSy, -accel, accel);
        sp = lastSp + MathHelper.clamp(sp - lastSp, -accel * 0.7f, accel * 0.7f);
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
}
