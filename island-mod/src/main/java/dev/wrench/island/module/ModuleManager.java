package dev.wrench.island.module;

import dev.wrench.island.IslandMod;
import net.minecraft.client.MinecraftClient;

import java.util.List;

public final class ModuleManager {
    public final KillAura killAura = new KillAura();
    public final TriggerBot triggerBot = new TriggerBot(killAura);
    public final XRay xray = new XRay();
    public final Freecam freecam = new Freecam();
    public final Arrows arrows = new Arrows();
    public final List<Module> all = List.of(killAura, triggerBot, xray, freecam, arrows);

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
