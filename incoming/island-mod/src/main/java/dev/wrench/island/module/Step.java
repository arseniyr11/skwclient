package dev.wrench.island.module;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributes;

/** Raises the player's step height attribute so you walk up blocks without jumping. Restores the original on disable. */
public final class Step extends Module {
    public final NumSetting height = add(new NumSetting("Высота", 1.0, 0.6, 2.5, 0.1));
    public final BoolSetting notSneaking = add(new BoolSetting("Не в приседе", true));

    private ClientPlayerEntity owner;
    private double original = Double.NaN;

    public Step() { super("Шаг"); }

    @Override protected void onDisable() { restore(MinecraftClient.getInstance().player); }

    @Override public void onNoWorld(MinecraftClient mc) { owner = null; original = Double.NaN; }

    private void restore(ClientPlayerEntity p) {
        if (p != null && p == owner && !Double.isNaN(original)) {
            EntityAttributeInstance a = p.getAttributeInstance(EntityAttributes.STEP_HEIGHT);
            if (a != null) a.setBaseValue(original);
        }
        original = Double.NaN;
    }

    @Override
    public void onTick(MinecraftClient mc) {
        ClientPlayerEntity p = mc.player;
        EntityAttributeInstance a = p.getAttributeInstance(EntityAttributes.STEP_HEIGHT);
        if (a == null) return;
        if (p != owner) { owner = p; original = Double.NaN; }
        if (Double.isNaN(original)) original = a.getBaseValue();

        double want = (notSneaking.get() && p.isSneaking()) || Freecam.active() ? original : height.get();
        if (a.getBaseValue() != want) a.setBaseValue(want);
    }
}
