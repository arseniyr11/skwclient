package dev.wrench.island.module;

/**
 * Removes the slowdown from using an item (eating, drinking, bow). The work is done by NoSlowMixin, which
 * replaces the value of ClientPlayerEntity.getActiveItemSpeedMultiplier. If that mixin could not be applied
 * the game still runs and this module simply does nothing.
 */
public final class NoSlow extends Module {
    public final NumSetting remaining = add(new NumSetting("Остаток замедления, %", 0, 0, 100, 5));

    private static volatile boolean active;
    private static volatile double remainingPct;

    public NoSlow() {
        super("НоуСлоу");
        remaining.onChange(() -> remainingPct = remaining.get());
        remainingPct = remaining.get();
    }

    public static boolean active() { return active; }

    /** 0 % keeps full speed, 100 % keeps the vanilla slowdown. */
    public static float apply(float vanilla) {
        double r = remainingPct / 100.0;
        return (float) (1.0 - (1.0 - vanilla) * r);
    }

    @Override protected void onEnable() { active = true; }
    @Override protected void onDisable() { active = false; }
}
