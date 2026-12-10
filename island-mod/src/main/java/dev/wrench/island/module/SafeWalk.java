package dev.wrench.island.module;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

/**
 * Presses the sneak key only while you are on the ground, pressing a movement key, and the box one step ahead
 * would drop further than "Допустимое падение". Sneak keeps you on the block; it also slows you down, that is
 * the normal vanilla sneak.
 */
public final class SafeWalk extends Module {
    public final NumSetting allowedDrop = add(new NumSetting("Допустимое падение", 0.6, 0.6, 3.0, 0.1));
    public final NumSetting lookahead = add(new NumSetting("Упреждение", 0.3, 0.1, 0.8, 0.05));
    public final BoolSetting notWhileJump = add(new BoolSetting("Не при прыжке", true));
    public final BoolSetting onlyBack = add(new BoolSetting("Только при движении назад", false));

    private boolean forced;

    public SafeWalk() { super("СейфВолк"); }

    @Override protected void onDisable() { release(MinecraftClient.getInstance()); }

    @Override public void onNoWorld(MinecraftClient mc) { forced = false; }

    private void release(MinecraftClient mc) {
        if (forced && mc != null && mc.options != null) mc.options.sneakKey.setPressed(false);
        forced = false;
    }

    @Override
    public void onTick(MinecraftClient mc) {
        ClientPlayerEntity p = mc.player;
        if (Freecam.active() || mc.currentScreen != null || p.isSpectator() || p.hasVehicle()
                || p.isTouchingWater() || p.isClimbing() || p.getAbilities().flying) { release(mc); return; }

        boolean fwd = mc.options.forwardKey.isPressed(), back = mc.options.backKey.isPressed();
        boolean left = mc.options.leftKey.isPressed(), right = mc.options.rightKey.isPressed();
        double f = (fwd ? 1 : 0) - (back ? 1 : 0), s = (left ? 1 : 0) - (right ? 1 : 0);
        if ((f == 0 && s == 0) || !p.isOnGround() || (notWhileJump.get() && mc.options.jumpKey.isPressed())
                || (onlyBack.get() && !back)) { release(mc); return; }

        double yaw = Math.toRadians(p.getYaw());
        double dx = -Math.sin(yaw) * f + Math.cos(yaw) * s;
        double dz = Math.cos(yaw) * f + Math.sin(yaw) * s;
        double len = Math.sqrt(dx * dx + dz * dz);
        if (len < 1.0e-6) { release(mc); return; }
        double step = Math.max(lookahead.get(), p.getVelocity().horizontalLength() * 1.5);
        dx = dx / len * step;
        dz = dz / len * step;

        Box ahead = p.getBoundingBox().offset(dx, -allowedDrop.get(), dz);
        boolean edge = mc.world.isSpaceEmpty(p, ahead);
        if (edge) {
            mc.options.sneakKey.setPressed(true);
            forced = true;
        } else {
            release(mc);
        }
    }
}
