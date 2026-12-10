package dev.wrench.island.module;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;

/** Places a selected block against the block face under the crosshair while the player is falling. */
public final class AutoClutch extends Module {
    public final ModeSetting blockPriority = add(new ModeSetting("Block Priority", 0,
            "Wool", "Terracotta", "Planks", "Ladder", "Any"));
    public final ModeSetting inventorySearch = add(new ModeSetting("Inventory Search", 1,
            "Hotbar", "Entire Inventory"));
    public final ModeSetting movementAssist = add(new ModeSetting("Movement Assist", 0,
            "Off", "Forward", "Back", "Left", "Right"));
    public final NumSetting fallDistance = add(new NumSetting("Fall Distance", 2.0, 0.5, 8.0, 0.5));

    private int cooldown;
    private int swappedSlot = -1;
    private int swappedButton = -1;
    private int previousHotbar = -1;
    private int temporaryHotbar = -1;
    private boolean pressedAssist;
    private KeyBinding assistKey;

    public AutoClutch() { super("Auto Clutch"); }

    @Override protected void onDisable() {
        restoreSwap();
        restoreHotbar();
        releaseAssist();
        cooldown = 0;
    }

    @Override public void onNoWorld(MinecraftClient mc) {
        restoreSwap();
        restoreHotbar();
        releaseAssist();
        cooldown = 0;
    }

    @Override public void onTick(MinecraftClient mc) {
        ClientPlayerEntity player = mc.player;
        if (player == null || mc.world == null || mc.interactionManager == null) return;
        if (cooldown > 0) cooldown--;

        if (swappedSlot >= 0) {
            restoreSwap();
            releaseAssist();
            return;
        }
        if (previousHotbar >= 0) {
            if (player.getInventory().getSelectedSlot() == temporaryHotbar) player.getInventory().setSelectedSlot(previousHotbar);
            previousHotbar = -1;
            temporaryHotbar = -1;
            releaseAssist();
            return;
        }

        boolean falling = !player.isOnGround() && player.fallDistance >= fallDistance.get()
                && player.getVelocity().y < -0.12 && !player.isTouchingWater()
                && !player.isClimbing() && !player.getAbilities().flying && !player.hasVehicle();
        if (!falling || mc.currentScreen != null || cooldown > 0) {
            releaseAssist();
            return;
        }

        if (!(mc.crosshairTarget instanceof BlockHitResult hit)
                || hit.getType() != HitResult.Type.BLOCK
                || !mc.world.getBlockState(hit.getBlockPos()).isSolidBlock(mc.world, hit.getBlockPos())) {
            releaseAssist();
            return;
        }

        int selected = findBlockSlot(player);
        if (selected < 0) {
            releaseAssist();
            return;
        }

        applyAssist(mc);
        if (selected >= 9) {
            int hotbar = player.getInventory().getSelectedSlot();
            mc.interactionManager.clickSlot(player.currentScreenHandler.syncId, selected,
                    hotbar, SlotActionType.SWAP, player);
            swappedSlot = selected;
            swappedButton = hotbar;
            place(mc, hit);
            cooldown = 3;
            return;
        }

        if (selected != player.getInventory().getSelectedSlot()) {
            previousHotbar = player.getInventory().getSelectedSlot();
            temporaryHotbar = selected;
            player.getInventory().setSelectedSlot(selected);
        }
        place(mc, hit);
    }

    private int findBlockSlot(ClientPlayerEntity player) {
        var inv = player.getInventory();
        for (int i = 0; i < 9; i++) if (matches(inv.getStack(i))) return i;
        if (inventorySearch.get() == 0) return -1;
        for (int i = 9; i < 36; i++) if (matches(inv.getStack(i))) return i;
        return -1;
    }

    private boolean matches(ItemStack stack) {
        if (stack.isEmpty() || !(stack.getItem() instanceof BlockItem)) return false;
        String id = Registries.ITEM.getId(stack.getItem()).getPath();
        return switch (blockPriority.get()) {
            case 0 -> id.endsWith("_wool");
            case 1 -> id.endsWith("_terracotta") || id.equals("terracotta");
            case 2 -> id.endsWith("_planks");
            case 3 -> id.equals("ladder");
            default -> true;
        };
    }

    private void place(MinecraftClient mc, BlockHitResult hit) {
        if (mc.player == null || mc.interactionManager == null) return;
        var result = mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, hit);
        if (result.isAccepted()) {
            mc.player.swingHand(Hand.MAIN_HAND);
            cooldown = 3;
        }
    }

    private void restoreHotbar() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (previousHotbar >= 0 && mc.player != null && mc.player.getInventory().getSelectedSlot() == temporaryHotbar) {
            mc.player.getInventory().setSelectedSlot(previousHotbar);
        }
        previousHotbar = -1;
        temporaryHotbar = -1;
    }

    private void restoreSwap() {
        if (swappedSlot < 0) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player != null && mc.interactionManager != null) {
            mc.interactionManager.clickSlot(mc.player.currentScreenHandler.syncId, swappedSlot,
                    swappedButton, SlotActionType.SWAP, mc.player);
        }
        swappedSlot = -1;
        swappedButton = -1;
    }

    private void applyAssist(MinecraftClient mc) {
        releaseAssist();
        assistKey = switch (movementAssist.get()) {
            case 1 -> mc.options.forwardKey;
            case 2 -> mc.options.backKey;
            case 3 -> mc.options.leftKey;
            case 4 -> mc.options.rightKey;
            default -> null;
        };
        if (assistKey != null) {
            assistKey.setPressed(true);
            pressedAssist = true;
        }
    }

    private void releaseAssist() {
        if (pressedAssist && assistKey != null) assistKey.setPressed(false);
        pressedAssist = false;
        assistKey = null;
    }
}
