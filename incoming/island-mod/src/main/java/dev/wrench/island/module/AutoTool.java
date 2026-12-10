package dev.wrench.island.module;

import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;

/**
 * While the attack key is held it selects the hotbar slot that breaks the targeted block fastest
 * (measured with the game's own getBlockBreakingSpeed, so enchantments and effects count), or the best
 * weapon for a living target. The previous slot is selected again afterwards. Runs at the start of the tick,
 * before vanilla input handling, so the block-breaking progress is not reset by a mid-break swap.
 */
public final class AutoTool extends Module {
    public final BoolSetting blocks = add(new BoolSetting("Инструмент для блоков", true));
    public final BoolSetting weapons = add(new BoolSetting("Оружие против существ", false));
    public final ModeSetting weaponPref = add(new ModeSetting("Приоритет оружия", 0, "Меч", "Топор"));
    public final BoolSetting restore = add(new BoolSetting("Возвращать слот", true));
    public final NumSetting restoreDelay = add(new NumSetting("Задержка возврата, тики", 3, 0, 20, 1));
    public final BoolSetting survivalOnly = add(new BoolSetting("Только в выживании", true));
    public final BoolSetting saveTools = add(new BoolSetting("Беречь почти сломанные", true));
    public final NumSetting minDurability = add(new NumSetting("Мин. прочность", 5, 1, 50, 1));
    public final BoolSetting notWhileUsing = add(new BoolSetting("Не менять при использовании", true));

    private int original = -1;
    private int ours = -1;
    private int idle;

    public AutoTool() { super("Автотул"); }

    @Override protected void onDisable() { forget(); }

    @Override public void onNoWorld(MinecraftClient mc) { forget(); }

    private void forget() {
        original = -1;
        ours = -1;
        idle = 0;
    }

    /** Called from the START_CLIENT_TICK hook. */
    public void beforeTick(MinecraftClient mc) {
        ClientPlayerEntity p = mc.player;
        if (!isEnabled() || p == null || mc.world == null || mc.interactionManager == null) return;
        PlayerInventory inv = p.getInventory();

        if (original >= 0 && inv.getSelectedSlot() != ours) forget();   // the player changed slots by hand

        int want = -1;
        if (mc.currentScreen == null && !Freecam.active() && mc.options.attackKey.isPressed()
                && !(survivalOnly.get() && !mc.interactionManager.getCurrentGameMode().isSurvivalLike())
                && !(notWhileUsing.get() && p.isUsingItem())) {
            HitResult t = mc.crosshairTarget;
            if (blocks.get() && t instanceof BlockHitResult b && b.getType() == HitResult.Type.BLOCK) {
                BlockState st = mc.world.getBlockState(b.getBlockPos());
                if (!st.isAir()) want = bestToolSlot(p, inv, st);
            } else if (weapons.get() && t instanceof EntityHitResult eh && eh.getEntity() instanceof LivingEntity) {
                want = bestWeaponSlot(inv);
            }
        }

        if (want >= 0) {
            idle = 0;
            if (want != inv.getSelectedSlot()) {
                if (original < 0) original = inv.getSelectedSlot();
                inv.setSelectedSlot(want);
                ours = want;
            }
        } else if (original >= 0) {
            if (!restore.get()) { forget(); return; }
            if (++idle > (int) restoreDelay.get()) {
                inv.setSelectedSlot(original);
                forget();
            }
        }
    }

    private boolean usable(ItemStack s) {
        if (!saveTools.get() || s.isEmpty() || !s.isDamageable()) return true;
        return s.getMaxDamage() - s.getDamage() > (int) minDurability.get();
    }

    /** Tries every hotbar slot with the game's own speed calculation, then puts the selection back. */
    private int bestToolSlot(ClientPlayerEntity p, PlayerInventory inv, BlockState st) {
        int cur = inv.getSelectedSlot();
        int best = cur;
        float bestSpeed = usable(inv.getStack(cur)) ? p.getBlockBreakingSpeed(st) : -1f;
        try {
            for (int i = 0; i < 9; i++) {
                if (i == cur || !usable(inv.getStack(i))) continue;
                inv.setSelectedSlot(i);
                float s = p.getBlockBreakingSpeed(st);
                if (s > bestSpeed + 1.0e-3f) { bestSpeed = s; best = i; }
            }
        } finally {
            inv.setSelectedSlot(cur);
        }
        return best;
    }

    private int bestWeaponSlot(PlayerInventory inv) {
        int cur = inv.getSelectedSlot();
        int best = -1, bestRank = rank(inv.getStack(cur));
        if (bestRank >= 0) best = cur;
        for (int i = 0; i < 9; i++) {
            if (!usable(inv.getStack(i))) continue;
            int r = rank(inv.getStack(i));
            if (r > bestRank) { bestRank = r; best = i; }
        }
        return best;
    }

    private int rank(ItemStack s) {
        boolean axeFirst = weaponPref.get() == 1;
        if (s.isIn(ItemTags.SWORDS)) return axeFirst ? 1 : 2;
        if (s.isIn(ItemTags.AXES)) return axeFirst ? 2 : 1;
        return -1;
    }
}
