package dev.wrench.island.module;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.registry.Registries;

import java.util.HashSet;
import java.util.Set;

/**
 * Face-culling xray: BlockMixin forces non-whitelisted blocks to draw no faces.
 * Vanilla renderer only (Sodium/Iris replace the code this hooks). Called from chunk-build threads.
 */
public final class XRay extends Module {
    public final BoolSetting ores = add(new BoolSetting("Ores", true));
    public final BoolSetting lava = add(new BoolSetting("Lava", false));
    public final BoolSetting spawners = add(new BoolSetting("Spawners", true));
    public final BoolSetting fullbright = add(new BoolSetting("Fullbright", true));

    private static volatile boolean active;
    private static volatile Set<Block> oreBlocks;
    private boolean addedNightVision;

    public XRay() {
        super("XRay");
        ores.onChange(XRay::reloadChunks);
        lava.onChange(XRay::reloadChunks);
        spawners.onChange(XRay::reloadChunks);
    }

    public static boolean active() { return active; }

    private static Set<Block> oreSet() {
        Set<Block> s = oreBlocks;
        if (s == null) {
            s = new HashSet<>();
            for (Block b : Registries.BLOCK) {
                String path = Registries.BLOCK.getId(b).getPath();
                if (path.endsWith("_ore") || path.equals("ancient_debris")) s.add(b);
            }
            oreBlocks = s;
        }
        return s;
    }

    /** Thread-safe: reads volatile settings only. */
    public boolean visible(BlockState state) {
        Block b = state.getBlock();
        if (ores.get() && oreSet().contains(b)) return true;
        if (lava.get() && b == Blocks.LAVA) return true;
        return spawners.get() && b == Blocks.SPAWNER;
    }

    public static XRay instance() { return dev.wrench.island.IslandMod.MODULES.xray; }

    private static void reloadChunks() {
        MinecraftClient mc = MinecraftClient.getInstance();
        mc.execute(() -> { if (mc.worldRenderer != null && mc.world != null) mc.worldRenderer.reload(); });
    }

    @Override protected void onEnable() { active = true; reloadChunks(); }

    @Override protected void onDisable() {
        active = false;
        MinecraftClient mc = MinecraftClient.getInstance();
        mc.execute(() -> {
            if (addedNightVision && mc.player != null) mc.player.removeStatusEffect(StatusEffects.NIGHT_VISION);
            addedNightVision = false;
        });
        reloadChunks();
    }

    @Override
    public void onTick(MinecraftClient mc) {
        if (fullbright.get()) {
            if (!mc.player.hasStatusEffect(StatusEffects.NIGHT_VISION)) {
                mc.player.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, StatusEffectInstance.INFINITE, 0, false, false));
                addedNightVision = true;
            }
        } else if (addedNightVision) {
            mc.player.removeStatusEffect(StatusEffects.NIGHT_VISION);
            addedNightVision = false;
        }
    }
}
