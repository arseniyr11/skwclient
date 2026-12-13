package dev.wrench.island.module;

import dev.wrench.island.IslandMod;
import net.minecraft.client.MinecraftClient;

import java.util.List;

public final class ModuleManager {
    public final KillAura killAura = new KillAura();
    public final TriggerBot triggerBot = new TriggerBot(killAura);
    public final AimAssist aimAssist = new AimAssist(killAura);
    public final Velocity velocity = new Velocity();
    public final Sprint sprint = new Sprint();
    public final NoSlow noSlow = new NoSlow();
    public final SafeWalk safeWalk = new SafeWalk();
    public final Step step = new Step();
    public final AutoTool autoTool = new AutoTool();
    public final FastPlace fastPlace = new FastPlace();
    public final AutoClutch autoClutch = new AutoClutch();
    public final AutoBridge autoBridge = new AutoBridge();
    public final AntiAfk antiAfk = new AntiAfk();
    public final XRay xray = new XRay();
    public final Freecam freecam = new Freecam();
    public final Arrows arrows = new Arrows();
    public final StackSize stackSize = new StackSize();
    public final List<Module> all = List.of(killAura, triggerBot, aimAssist, velocity, sprint, noSlow, safeWalk,
            step, autoTool, fastPlace, autoClutch, autoBridge, antiAfk, xray, freecam, arrows, stackSize);

    /** Start of every client tick, before vanilla input handling. */
    public void beforeTick(MinecraftClient mc) {
        try {
            velocity.beforeTick(mc);
        } catch (Throwable t) {
            IslandMod.LOG.error("module {} failed and was disabled", velocity.name, t);
            velocity.setEnabled(false);
        }
        try {
            autoTool.beforeTick(mc);
        } catch (Throwable t) {
            IslandMod.LOG.error("module {} failed and was disabled", autoTool.name, t);
            autoTool.setEnabled(false);
        }
        try {
            autoBridge.beforeTick(mc);
        } catch (Throwable t) {
            IslandMod.LOG.error("module {} failed and was disabled", autoBridge.name, t);
            autoBridge.setEnabled(false);
        }
    }

    public void tick(MinecraftClient mc) {
        boolean inWorld = mc.player != null && mc.world != null && mc.interactionManager != null;
        for (Module m : all) {
            if (!m.isEnabled()) continue;
            try {
                if (inWorld) m.onTick(mc); else m.onNoWorld(mc);
            } catch (Throwable t) {
                IslandMod.LOG.error("module {} failed and was disabled", m.name, t);
                m.setEnabled(false);
            }
        }
    }
}
