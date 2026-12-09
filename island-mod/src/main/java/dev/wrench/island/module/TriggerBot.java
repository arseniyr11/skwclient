package dev.wrench.island.module;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.passive.TameableEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.Vec3d;

import java.util.Random;

/**
 * Attacks only when the vanilla crosshair target passes every filter and the attack cooldown is ready.
 * Never rotates the player and never picks a target itself. Delay values are UNCALIBRATED.
 */
public final class TriggerBot extends Module {
    private static final int MIN_HIT_GAP_TICKS = 3;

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
    public final NumSetting cooldown = add(new NumSetting("Перезарядка", 0.95, 0.5, 1.0, 0.01));
    public final NumSetting reactMin = add(new NumSetting("Мин. реакция", 0, 0, 10, 1));
    public final NumSetting reactMax = add(new NumSetting("Макс. реакция", 2, 0, 10, 1));
    public final NumSetting missChance = add(new NumSetting("Промахи, %", 0, 0, 20, 1));

    private final KillAura killAura;
    private final Random rng = new Random();
    private Entity acquired;
    private int reactionTicks;
    private int critWaitedTicks;
    private int ticksSinceHit = 100;
    private double threshold = 0.95;

    TriggerBot(KillAura killAura) {
        super("Триггер");
        this.killAura = killAura;
    }

    @Override protected void onEnable() {
        threshold = cooldown.get();
        ticksSinceHit = 100;
    }

    @Override protected void onDisable() { resetAcquire(); }

    @Override public void onNoWorld(MinecraftClient mc) { resetAcquire(); }

    private void resetAcquire() {
        acquired = null;
        reactionTicks = 0;
        critWaitedTicks = 0;
    }

    @Override
    public void onTick(MinecraftClient mc) {
        ClientPlayerEntity p = mc.player;
        if (ticksSinceHit < 100) ticksSinceHit++;

        Entity e = candidate(mc, p);
        if (e == null) { resetAcquire(); return; }
        if (e != acquired) {
            acquired = e;
            reactionTicks = rollReaction();
            critWaitedTicks = 0;
        }
        if (reactionTicks > 0) { reactionTicks--; return; }
        if (ticksSinceHit < MIN_HIT_GAP_TICKS) return;
        if (p.getAttackCooldownProgress(0.5f) < threshold) return;

        if (crits.get() && !canCrit(p)) {
            int limit = (int) critWait.get();
            if (limit == 0 || ++critWaitedTicks <= limit) return;
        }

        ticksSinceHit = 0;
        critWaitedTicks = 0;
        threshold = Math.min(1.0, cooldown.get() + rng.nextDouble() * 0.05);

        if (missChance.get() > 0 && rng.nextDouble() * 100.0 < missChance.get()) {
            p.swingHand(Hand.MAIN_HAND);
            return;
        }
        mc.interactionManager.attackEntity(p, e);
        p.swingHand(Hand.MAIN_HAND);
    }

    /** Returns the crosshair entity if every enabled filter accepts it, else null. */
    private Entity candidate(MinecraftClient mc, ClientPlayerEntity p) {
        if (mc.currentScreen != null || p.isSpectator() || !p.isAlive() || p.isUsingItem()) return null;
        if (killAura.hasTarget()) return null;
        if (holdKey.get() && !mc.options.attackKey.isPressed()) return null;
        if (weaponOnly.get() && !holdingWeapon(p)) return null;
        if (!(mc.crosshairTarget instanceof EntityHitResult hit)) return null;

        Entity e = hit.getEntity();
        if (!Targets.valid(mc, e, players.get(), hostiles.get(), passives.get(), invisible.get())) return null;
        LivingEntity le = (LivingEntity) e;
        if (ignoreTeam.get() && p.isTeammate(e)) return null;
        if (ignoreTamed.get() && e instanceof TameableEntity pet && pet.isTamed()) return null;
        if (ignoreBlocking.get() && le.isBlocking()) return null;
        if (waitIFrames.get() && le.hurtTime > 0) return null;

        Vec3d eye = p.getEyePos();
        if (eye.distanceTo(Targets.closestPoint(e.getBoundingBox(), eye)) > maxRange.get()) return null;
        return e;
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
