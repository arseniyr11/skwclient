package dev.wrench.island.module;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.Hand;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Does a small random action every few seconds so servers do not mark you as AFK. Any real key press or an
 * open screen resets the timer, so it never fights your own input. Interval values are in seconds.
 */
public final class AntiAfk extends Module {
    public final NumSetting minSeconds = add(new NumSetting("Мин. интервал, сек", 20, 5, 300, 1));
    public final NumSetting maxSeconds = add(new NumSetting("Макс. интервал, сек", 45, 5, 300, 1));
    public final BoolSetting jump = add(new BoolSetting("Прыжок", true));
    public final BoolSetting turn = add(new BoolSetting("Поворот", true));
    public final BoolSetting walk = add(new BoolSetting("Шаг вперёд-назад", false));
    public final BoolSetting swing = add(new BoolSetting("Взмах руки", false));
    public final NumSetting turnAngle = add(new NumSetting("Угол поворота", 15, 3, 60, 1));

    private final Random rng = new Random();
    private int countdown = -1;
    private int jumpHold, walkTicks, undoIn;
    private float undoYaw;
    private boolean forcedJump, forcedFwd, forcedBack;

    public AntiAfk() { super("Анти-АФК"); }

    @Override protected void onEnable() { countdown = -1; }

    @Override protected void onDisable() { release(MinecraftClient.getInstance()); }

    @Override public void onNoWorld(MinecraftClient mc) {
        forcedJump = forcedFwd = forcedBack = false;
        jumpHold = walkTicks = undoIn = 0;
        countdown = -1;
    }

    private void release(MinecraftClient mc) {
        if (mc != null && mc.options != null) {
            if (forcedJump) mc.options.jumpKey.setPressed(false);
            if (forcedFwd) mc.options.forwardKey.setPressed(false);
            if (forcedBack) mc.options.backKey.setPressed(false);
        }
        forcedJump = forcedFwd = forcedBack = false;
        jumpHold = walkTicks = undoIn = 0;
    }

    private int rollInterval() {
        int lo = (int) minSeconds.get(), hi = Math.max(lo, (int) maxSeconds.get());
        return (lo + rng.nextInt(hi - lo + 1)) * 20;
    }

    private boolean userActive(MinecraftClient mc) {
        return (!forcedFwd && mc.options.forwardKey.isPressed()) || (!forcedBack && mc.options.backKey.isPressed())
                || mc.options.leftKey.isPressed() || mc.options.rightKey.isPressed()
                || (!forcedJump && mc.options.jumpKey.isPressed()) || mc.options.sneakKey.isPressed()
                || mc.options.attackKey.isPressed() || mc.options.useKey.isPressed();
    }

    @Override
    public void onTick(MinecraftClient mc) {
        ClientPlayerEntity p = mc.player;
        if (countdown < 0) countdown = rollInterval();

        // finish actions that are already running
        if (jumpHold > 0 && --jumpHold == 0 && forcedJump) { mc.options.jumpKey.setPressed(false); forcedJump = false; }
        if (walkTicks > 0) {
            walkTicks--;
            if (walkTicks == 4 && forcedFwd) {
                mc.options.forwardKey.setPressed(false);
                forcedFwd = false;
                mc.options.backKey.setPressed(true);
                forcedBack = true;
            } else if (walkTicks == 0 && forcedBack) {
                mc.options.backKey.setPressed(false);
                forcedBack = false;
            }
        }
        if (undoIn > 0 && --undoIn == 0) p.setYaw(p.getYaw() - undoYaw);

        if (mc.currentScreen != null || Freecam.active() || p.isSpectator() || !p.isAlive()) { countdown = rollInterval(); return; }
        if (userActive(mc)) { release(mc); countdown = rollInterval(); return; }
        if (jumpHold > 0 || walkTicks > 0 || undoIn > 0) return;
        if (--countdown > 0) return;
        countdown = rollInterval();

        List<Runnable> actions = new ArrayList<>();
        if (jump.get() && p.isOnGround()) actions.add(() -> {
            mc.options.jumpKey.setPressed(true);
            forcedJump = true;
            jumpHold = 2;
        });
        if (turn.get()) actions.add(() -> {
            float a = (float) turnAngle.get() * (0.6f + rng.nextFloat() * 0.4f) * (rng.nextBoolean() ? 1 : -1);
            p.setYaw(p.getYaw() + a);
            undoYaw = a;
            undoIn = 12 + rng.nextInt(10);
        });
        if (walk.get()) actions.add(() -> {
            mc.options.forwardKey.setPressed(true);
            forcedFwd = true;
            walkTicks = 8;
        });
        if (swing.get()) actions.add(() -> p.swingHand(Hand.MAIN_HAND));
        if (!actions.isEmpty()) actions.get(rng.nextInt(actions.size())).run();
    }
}
