package dev.wrench.island.module;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;

/** Holds the vanilla sprint key while forward is pressed, so every vanilla sprint rule (hunger, blindness, walls) still applies. */
public final class Sprint extends Module {
    public final BoolSetting notWhileUsing = add(new BoolSetting("Не бежать при еде и щите", true));
    public final BoolSetting groundOnly = add(new BoolSetting("Только на земле", false));
    public final BoolSetting notWhileSneak = add(new BoolSetting("Не бежать в приседе", true));

    private boolean forced;

    public Sprint() { super("Спринт"); }

    @Override protected void onDisable() { release(MinecraftClient.getInstance()); }

    @Override public void onNoWorld(MinecraftClient mc) { forced = false; }

    private void release(MinecraftClient mc) {
        if (forced && mc != null && mc.options != null) mc.options.sprintKey.setPressed(false);
        forced = false;
    }

    @Override
    public void onTick(MinecraftClient mc) {
        ClientPlayerEntity p = mc.player;
        boolean want = !Freecam.active() && mc.currentScreen == null && mc.options.forwardKey.isPressed()
                && !(notWhileUsing.get() && p.isUsingItem())
                && !(groundOnly.get() && !p.isOnGround())
                && !(notWhileSneak.get() && p.isSneaking());
        if (want) {
            mc.options.sprintKey.setPressed(true);
            forced = true;
        } else {
            release(mc);
        }
    }
}
