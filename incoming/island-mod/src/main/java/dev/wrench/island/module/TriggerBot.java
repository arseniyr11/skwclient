package dev.wrench.island.module;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.passive.TameableEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;

import java.util.Optional;
import java.util.Random;

/**
 * Auto-attack: every tick it casts its own ray along the look vector (not the per-frame vanilla crosshair),
 * and hits the first living entity on that ray when every filter accepts it. It never rotates the player
 * and never picks a target itself. All delays can be set to exactly 0. Delay values are UNCALIBRATED.
 */
public final class TriggerBot extends Module {
    private static final int LOSS_GRACE_TICKS = 3;

    public final BoolSetting players = add(new BoolSetting("Игроки", true));
    public final BoolSetting hostiles = add(new BoolSetting("Враждебные", true));
    public final BoolSetting passives = add(new BoolSetting("Мирные и NPC", true));
    public final BoolSetting invisible = add(new BoolSetting("Невидимые", true));
    public final BoolSetting ignoreTeam = add(new BoolSetting("Не трогать союзников", true));
    public final BoolSetting ignoreTamed = add(new BoolSetting("Не трогать питомцев", true));
    public final BoolSetting ignoreBlocking = add(new BoolSetting("Не атаковать со щитом", false));
    public final BoolSetting waitIFrames = add(new BoolSetting("Учитывать неуязвимость", false));
    public final BoolSetting weaponOnly = add(new BoolSetting("Только оружие", false));
    public final BoolSetting holdKey = add(new BoolSetting("Удерживать ЛКМ", false));
    public final BoolSetting crits = add(new BoolSetting("Критические удары", false));
    public final NumSetting critWait = add(new NumSetting("Ожидание крита", 0, 0, 40, 1));
    public final NumSetting maxRange = add(new NumSetting("Дистанция", 3.0, 1.0, 6.0, 0.1));
    public final NumSetting cooldown = add(new NumSetting("Перезарядка", 0.95, 0.0, 1.0, 0.01));
    public final BoolSetting cooldownJitter = add(new BoolSetting("Разброс перезарядки", true));
    public final NumSetting hitGap = add(new NumSetting("Пауза между ударами", 0, 0, 20, 1));
    public final NumSetting reactMin = add(new NumSetting("Мин. реакция", 0, 0, 10, 1));
    public final NumSetting reactMax = add(new NumSetting("Макс. реакция", 0, 0, 10, 1));
    public final NumSetting missChance = add(new NumSetting("Промахи, %", 0, 0, 20, 1));
    public final BoolSetting noAirSwing = add(new BoolSetting("Не бить воздух", true));
    public final BoolSetting trapBypass = add(new BoolSetting("Обход ловушек", true));
    public final NumSetting minAge = add(new NumSetting("Мин. возраст цели, тики", 10, 0, 100, 1));

    private final KillAura killAura;
    private final Random rng = new Random();
    private Entity acquired;
    private int reactionTicks;
    private int critWaitedTicks;
    private int lostTicks;
    private int pauseTicks;
    private int ticksSinceHit = 1000;
    private double threshold = 0.95;

    TriggerBot(KillAura killAura) {
        super("Триггер");
        this.killAura = killAura;
        cooldown.onChange(this::rollThreshold);
    }

    @Override protected void onEnable() {
        rollThreshold();
        ticksSinceHit = 1000;
        pauseTicks = 0;
    }

    @Override protected void onDisable() { resetAcquire(); }

    @Override public void onNoWorld(MinecraftClient mc) { resetAcquire(); }

    private void resetAcquire() {
        acquired = null;
        reactionTicks = 0;
        critWaitedTicks = 0;
        lostTicks = 0;
        pauseTicks = 0;
    }

    /** With cooldown 0 the threshold is exactly 0; the jitter only applies above 0. */
    private void rollThreshold() {
        double c = cooldown.get();
        threshold = (cooldownJitter.get() && c > 0.0) ? Math.min(1.0, c + rng.nextDouble() * 0.05) : c;
    }

    @Override
    public void onTick(MinecraftClient mc) {
        ClientPlayerEntity p = mc.player;
        if (ticksSinceHit < 1000) ticksSinceHit++;

        Entity e = candidate(mc, p);
        if (e == null) {
            if (++lostTicks > LOSS_GRACE_TICKS) resetAcquire();
            return;
        }
        lostTicks = 0;
        if (e != acquired) {
            acquired = e;
            reactionTicks = rollReaction();
            critWaitedTicks = 0;
        }
        if (reactionTicks > 0) { reactionTicks--; return; }
        if (pauseTicks > 0) { pauseTicks--; return; }
        if (ticksSinceHit < (int) hitGap.get()) return;
        if (p.getAttackCooldownProgress(0.5f) < threshold) return;

        if (crits.get() && !canCrit(p)) {
            int limit = (int) critWait.get();
            if (limit == 0 || ++critWaitedTicks <= limit) return;
        }

        if (missChance.get() > 0 && rng.nextDouble() * 100.0 < missChance.get()) {
            ticksSinceHit = 0;
            critWaitedTicks = 0;
            rollThreshold();
            if (noAirSwing.get()) pauseTicks = 2 + rng.nextInt(4);
            else p.swingHand(Hand.MAIN_HAND);
            return;
        }

        ticksSinceHit = 0;
        critWaitedTicks = 0;
        rollThreshold();
        mc.interactionManager.attackEntity(p, e);
        p.swingHand(Hand.MAIN_HAND);
    }

    /** Returns the entity on the look ray if every enabled filter accepts it, else null. */
    private Entity candidate(MinecraftClient mc, ClientPlayerEntity p) {
        if (mc.currentScreen != null || p.isSpectator() || !p.isAlive() || p.isUsingItem()) return null;
        if (killAura.hasTarget()) return null;
        if (holdKey.get() && !mc.options.attackKey.isPressed()) return null;
        if (weaponOnly.get() && !holdingWeapon(p)) return null;

        Vec3d eye = p.getEyePos();
        double reach = maxRange.get();
        Vec3d end = eye.add(p.getRotationVector().multiply(reach));

        Entity e = null;
        double bestSq = Double.MAX_VALUE;
        for (Entity c : mc.world.getEntities()) {
            if (c == p || !(c instanceof LivingEntity)) continue;
            if (c.squaredDistanceTo(p) > (reach + 4.0) * (reach + 4.0)) continue;
            Optional<Vec3d> hit = c.getBoundingBox().expand(c.getTargetingMargin()).raycast(eye, end);
            if (hit.isEmpty()) continue;
            double d = eye.squaredDistanceTo(hit.get());
            if (d < bestSq) { e = c; bestSq = d; }
        }
        if (e == null) return null;

        // A block between the eye and the entity means the hit would be into the wall.
        if (mc.crosshairTarget instanceof BlockHitResult b && b.getType() == HitResult.Type.BLOCK
                && eye.squaredDistanceTo(b.getPos()) < bestSq) return null;

        if (!Targets.valid(mc, e, players.get(), hostiles.get(), passives.get(), invisible.get())) return null;
        LivingEntity le = (LivingEntity) e;
        if (ignoreTeam.get() && p.isTeammate(e)) return null;
        if (ignoreTamed.get() && e instanceof TameableEntity pet && pet.isTamed()) return null;
        if (ignoreBlocking.get() && le.isBlocking()) return null;
        if (waitIFrames.get() && le.hurtTime > 0) return null;
        if (trapBypass.get() && looksLikeTrap(mc, p, e)) return null;
        return e;
    }

    /**
     * Heuristics for the usual bait entities (short-lived, invisible, or not in the tab list).
     * UNCALIBRATED: which of these a given server actually uses is unknown, tune "Мин. возраст цели".
     */
    private boolean looksLikeTrap(MinecraftClient mc, ClientPlayerEntity p, Entity e) {
        if (e.age < (int) minAge.get()) return true;
        if (e instanceof PlayerEntity pl) {
            if (mc.getNetworkHandler() == null || mc.getNetworkHandler().getPlayerListEntry(pl.getUuid()) == null) return true;
        } else if (e.isInvisible()) {
            return true;
        }
        return !p.canSee(e);
    }

    private int rollReaction() {
        int lo = (int) reactMin.get();
        int hi = Math.max(lo, (int) reactMax.get());
        return lo + rng.nextInt(hi - lo + 1);
    }

    private static boolean holdingWeapon(ClientPlayerEntity p) {
        ItemStack s = p.getMainHandStack();
        return s.isIn(ItemTags.SWORDS) || s.isIn(ItemTags.AXES);
    }

    /** Vanilla critical-hit conditions for the attacker. */
    private static boolean canCrit(ClientPlayerEntity p) {
        return p.fallDistance > 0 && !p.isOnGround() && !p.isClimbing() && !p.isTouchingWater()
                && !p.hasVehicle() && !p.isSprinting() && !p.hasStatusEffect(StatusEffects.BLINDNESS);
    }
}
