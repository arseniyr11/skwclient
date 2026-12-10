package dev.wrench.island.module;

import dev.wrench.island.mixin.MinecraftClientAccessor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.BlockItem;

/**
 * Shortens the vanilla delay between two uses of the use key (4 ticks). Interval 1 places every tick.
 * Needs MinecraftClientAccessor from the optional mixin config; without it the module reports it and turns itself off.
 */
public final class FastPlace extends Module {
    public final NumSetting interval = add(new NumSetting("Интервал, тики", 1, 1, 4, 1));
    public final BoolSetting blocksOnly = add(new BoolSetting("Только блоки", true));

    public FastPlace() { super("Быстрая постановка"); }

    @Override
    public void onTick(MinecraftClient mc) {
        if (mc.currentScreen != null || !mc.options.useKey.isPressed()) return;
        if (blocksOnly.get() && !(mc.player.getMainHandStack().getItem() instanceof BlockItem)) return;
        MinecraftClientAccessor acc = (MinecraftClientAccessor) (Object) mc;
        int target = Math.max(0, (int) interval.get() - 1);
        if (acc.wrench$getItemUseCooldown() > target) acc.wrench$setItemUseCooldown(target);
    }
}
