package dev.wrench.island.module;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.Vec3d;

import java.util.Random;

/**
 * Scales the knockback you take. The velocity at the end of the previous tick is the baseline; whatever the
 * server added before the next tick starts (a velocity packet) is multiplied by the percentages below.
 * 100 % is vanilla, 0 % ignores the knockback completely. The server still applies its own knockback.
 */
public final class Velocity extends Module {
    public final NumSetting horizontal = add(new NumSetting("Горизонталь, %", 0, 0, 100, 1));
    public final NumSetting vertical = add(new NumSetting("Вертикаль, %", 100, 0, 100, 1));
    public final NumSetting chance = add(new NumSetting("Шанс срабатывания, %", 100, 0, 100, 1));
    public final BoolSetting onlyDamage = add(new BoolSetting("Только при уроне", true));
    public final BoolSetting onlyGround = add(new BoolSetting("Только на земле", false));

    private final Random rng = new Random();
    private Vec3d baseline;

    public Velocity() { super("Велосити"); }

    @Override protected void onDisable() { baseline = null; }

    @Override public void onNoWorld(MinecraftClient mc) { baseline = null; }

    /** Start of the client tick: network packets are already handled, the player has not moved yet. */
    public void beforeTick(MinecraftClient mc) {
        ClientPlayerEntity p = mc.player;
        if (!isEnabled() || p == null || mc.world == null || baseline == null || Freecam.active()) return;
        Vec3d cur = p.getVelocity();
        Vec3d d = cur.subtract(baseline);
        if (Math.hypot(d.x, d.z) < 0.08 && Math.abs(d.y) < 0.12) return;
        if (onlyDamage.get() && p.hurtTime <= 0) return;
        if (onlyGround.get() && !p.isOnGround()) return;
        if (chance.get() < 100 && rng.nextDouble() * 100.0 >= chance.get()) return;

        double h = horizontal.get() / 100.0, v = vertical.get() / 100.0;
        p.setVelocity(baseline.x + d.x * h, baseline.y + d.y * v, baseline.z + d.z * h);
    }

    @Override
    public void onTick(MinecraftClient mc) {
        baseline = mc.player.getVelocity();
    }
}
