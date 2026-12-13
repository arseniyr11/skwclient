package dev.wrench.island.module;

import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/**
 * Changes the item stack limit only when the integrated singleplayer server is running.
 * A remote multiplayer server remains authoritative and keeps its own stack limits.
 */
public final class StackSize extends Module {
    public final NumSetting maxStackSize = add(
            new NumSetting("Максимум в стаке", 1000, 64, 1000, 1));

    private static volatile boolean active;
    private static volatile int configuredMax = 1000;
    private boolean remoteWarningShown;

    public StackSize() {
        super("Размер стака");
        maxStackSize.onChange(() -> configuredMax = (int) maxStackSize.get());
    }

    @Override
    protected void onEnable() {
        configuredMax = (int) maxStackSize.get();
        active = true;
        remoteWarningShown = false;
    }

    @Override
    protected void onDisable() {
        active = false;
        remoteWarningShown = false;
    }

    @Override
    public void onTick(MinecraftClient mc) {
        if (mc.player == null || mc.world == null) return;
        if (mc.getServer() == null) {
            if (!remoteWarningShown) {
                mc.player.sendMessage(Text.literal(
                        "Размер стака работает только в одиночном мире: лимит сетевого сервера изменить нельзя."
                ).formatted(Formatting.YELLOW), true);
                remoteWarningShown = true;
            }
        } else {
            remoteWarningShown = false;
        }
    }

    @Override
    public void onNoWorld(MinecraftClient mc) {
        remoteWarningShown = false;
    }

    /** Called by the Item mixin on both logical sides of an integrated singleplayer world. */
    public static int applyConfiguredMax(int vanillaMax) {
        if (!active || vanillaMax <= 1) return vanillaMax;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.getServer() == null) return vanillaMax;
        return Math.max(vanillaMax, Math.min(1000, configuredMax));
    }
}
