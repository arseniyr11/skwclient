package dev.wrench.island.module;

import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.item.BlockItem;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Places a block beside the solid block below the player's feet and automates
 * the movement pattern selected in the settings.
 */
public final class AutoBridge extends Module {
    public final ModeSetting style = add(new ModeSetting("Стиль", 0,
            "Прямо", "Ниндзя", "Диагональ", "Назад"));
    public final NumSetting placeDelay = add(new NumSetting("Задержка постановки, тики", 1, 1, 4, 1));
    public final NumSetting diagonalSwitch = add(new NumSetting("Смена стороны A/D, тики", 2, 1, 8, 1));
    public final NumSetting ninjaSneakTicks = add(new NumSetting("Ниндзя: приседание, тики", 1, 1, 3, 1));
    public final NumSetting jumpEveryBlocks = add(new NumSetting("Прыжок через N блоков", 0, 0, 12, 1));
    public final BoolSetting autoSprint = add(new BoolSetting("Автобег", true));

    private final Map<KeyBinding, Boolean> forcedKeys = new IdentityHashMap<>();
    private int placeCooldown;
    private int diagonalTicks;
    private int sneakTicksRemaining;
    private int crossedBlocks;
    private int lastX = Integer.MIN_VALUE;
    private int lastZ = Integer.MIN_VALUE;
    private boolean jumpPending;

    public AutoBridge() {
        super("AutoBridge");
    }

    /** Called at START_CLIENT_TICK, before vanilla movement input is processed. */
    public void beforeTick(MinecraftClient mc) {
        if (!isEnabled()) {
            releaseKeys();
            return;
        }

        ClientPlayerEntity player = mc.player;
        if (player == null || mc.world == null || mc.interactionManager == null
                || mc.currentScreen != null || Freecam.active()
                || player.isSpectator() || player.hasVehicle()
                || player.isTouchingWater() || player.isClimbing()
                || player.getAbilities().flying
                || !(player.getMainHandStack().getItem() instanceof BlockItem)) {
            stop();
            return;
        }

        if (placeCooldown > 0) placeCooldown--;

        int selectedStyle = style.get();
        boolean backwards = selectedStyle == 3;
        boolean diagonal = selectedStyle == 2;

        // Force one direction and suppress its opposite while this module is active.
        forceKey(mc.options.forwardKey, !backwards);
        forceKey(mc.options.backKey, backwards);

        if (diagonal) {
            int interval = Math.max(1, (int) diagonalSwitch.get());
            boolean left = ((diagonalTicks / interval) & 1) == 0;
            forceKey(mc.options.leftKey, left);
            forceKey(mc.options.rightKey, !left);
            diagonalTicks++;
        } else {
            releaseKey(mc.options.leftKey);
            releaseKey(mc.options.rightKey);
            diagonalTicks = 0;
        }

        Direction placeDirection = directionFromYaw(player.getYaw());
        if (backwards) placeDirection = placeDirection.getOpposite();

        boolean placed = false;
        if (placeCooldown <= 0) {
            placed = placeNextBlock(mc, player, placeDirection);
            if (placed) placeCooldown = Math.max(0, (int) placeDelay.get() - 1);
        }

        if (selectedStyle == 1 && placed) {
            sneakTicksRemaining = (int) ninjaSneakTicks.get();
        }
        if (selectedStyle == 1 && sneakTicksRemaining > 0) {
            forceKey(mc.options.sneakKey, true);
            sneakTicksRemaining--;
        } else {
            releaseKey(mc.options.sneakKey);
            if (selectedStyle != 1) sneakTicksRemaining = 0;
        }

        if (autoSprint.get() && !backwards && !player.isUsingItem() && !player.isSneaking()) {
            forceKey(mc.options.sprintKey, true);
        } else {
            releaseKey(mc.options.sprintKey);
        }

        updateJump(mc, player);
    }

    @Override
    protected void onDisable() {
        stop();
    }

    @Override
    public void onNoWorld(MinecraftClient mc) {
        stop();
    }

    private boolean placeNextBlock(MinecraftClient mc, ClientPlayerEntity player, Direction direction) {
        // The block directly below the player's feet is the anchor for the next bridge block.
        BlockPos support = BlockPos.ofFloored(player.getX(), player.getY(), player.getZ()).down();
        BlockState supportState = mc.world.getBlockState(support);
        if (!supportState.isSolidBlock(mc.world, support)) return false;

        BlockPos target = support.offset(direction);
        if (!mc.world.getBlockState(target).isReplaceable()) return false;

        Vec3d hitPos = Vec3d.ofCenter(support).add(
                direction.getOffsetX() * 0.5,
                direction.getOffsetY() * 0.5,
                direction.getOffsetZ() * 0.5
        );
        BlockHitResult hit = new BlockHitResult(hitPos, direction, support, false);
        var result = mc.interactionManager.interactBlock(player, Hand.MAIN_HAND, hit);
        if (!result.isAccepted()) return false;

        player.swingHand(Hand.MAIN_HAND);
        return true;
    }

    private void updateJump(MinecraftClient mc, ClientPlayerEntity player) {
        int interval = (int) jumpEveryBlocks.get();
        if (interval <= 0) {
            releaseKey(mc.options.jumpKey);
            crossedBlocks = 0;
            jumpPending = false;
            lastX = Integer.MIN_VALUE;
            lastZ = Integer.MIN_VALUE;
            return;
        }

        BlockPos current = player.getBlockPos();
        int x = current.getX();
        int z = current.getZ();
        if (lastX == Integer.MIN_VALUE) {
            lastX = x;
            lastZ = z;
        } else if (x != lastX || z != lastZ) {
            crossedBlocks++;
            lastX = x;
            lastZ = z;
        }

        if (crossedBlocks >= interval) jumpPending = true;
        if (jumpPending && player.isOnGround()) {
            forceKey(mc.options.jumpKey, true);
            crossedBlocks = 0;
            jumpPending = false;
        } else {
            releaseKey(mc.options.jumpKey);
        }
    }

    private Direction directionFromYaw(float yaw) {
        int quadrant = Math.floorMod(Math.round(yaw / 90.0f), 4);
        return switch (quadrant) {
            case 0 -> Direction.SOUTH;
            case 1 -> Direction.WEST;
            case 2 -> Direction.NORTH;
            default -> Direction.EAST;
        };
    }

    /**
     * Temporarily changes a key state but remembers its previous value, so disabling
     * the module never leaves movement keys stuck.
     */
    private void forceKey(KeyBinding key, boolean pressed) {
        Boolean original = forcedKeys.get(key);
        if (original == null) {
            if (key.isPressed() != pressed) {
                forcedKeys.put(key, key.isPressed());
                key.setPressed(pressed);
            }
            return;
        }

        if (pressed == original) {
            key.setPressed(original);
            forcedKeys.remove(key);
        } else {
            key.setPressed(pressed);
        }
    }

    private void releaseKey(KeyBinding key) {
        Boolean original = forcedKeys.remove(key);
        if (original != null) key.setPressed(original);
    }

    private void releaseKeys() {
        for (Map.Entry<KeyBinding, Boolean> entry : forcedKeys.entrySet()) {
            entry.getKey().setPressed(entry.getValue());
        }
        forcedKeys.clear();
    }

    private void stop() {
        releaseKeys();
        placeCooldown = 0;
        diagonalTicks = 0;
        sneakTicksRemaining = 0;
        crossedBlocks = 0;
        lastX = Integer.MIN_VALUE;
        lastZ = Integer.MIN_VALUE;
        jumpPending = false;
    }
}
