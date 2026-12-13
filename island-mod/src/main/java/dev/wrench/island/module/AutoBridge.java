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
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Places bridge blocks from the block under the player. Diagonal mode follows the
 * camera's diagonal forward vector and alternates the two cardinal axes of that vector.
 */
public final class AutoBridge extends Module {
    public final ModeSetting style = add(new ModeSetting("Стиль", 0,
            "Прямо", "Ниндзя", "Диагональ", "Назад"));
    public final NumSetting placeDelay = add(new NumSetting("Задержка постановки, тики", 1, 1, 4, 1));
    public final NumSetting diagonalSwitch = add(new NumSetting("Блоков на одну ось", 1, 1, 8, 1));
    public final NumSetting ninjaSneakTicks = add(new NumSetting("Ниндзя: приседание, тики", 1, 1, 3, 1));
    public final NumSetting jumpEveryBlocks = add(new NumSetting("Прыжок через N блоков", 0, 0, 12, 1));
    public final BoolSetting autoSprint = add(new BoolSetting("Автобег", true));
    public final BoolSetting stopWhenBlocksEnd = add(new BoolSetting("Автостоп при окончании блоков", true));
    public final NumSetting retreatTicksSetting = add(new NumSetting("Отход назад, тики", 4, 1, 10, 1));
    public final BoolSetting warnAboutGaps = add(new BoolSetting("Предупреждать о дырках", true));
    public final NumSetting gapScanDistance = add(new NumSetting("Дистанция проверки дырок", 4, 2, 8, 1));

    private final Map<KeyBinding, Boolean> forcedKeys = new IdentityHashMap<>();
    private int placeCooldown;
    private int diagonalAxisCount;
    private int diagonalAxisIndex;
    private int sneakTicksRemaining;
    private int crossedBlocks;
    private int lastX = Integer.MIN_VALUE;
    private int lastZ = Integer.MIN_VALUE;
    private boolean jumpPending;
    private boolean retreating;
    private int retreatTicksRemaining;
    private int gapWarningCooldown;

    public AutoBridge() { super("AutoBridge"); }

    /** Called at START_CLIENT_TICK, before vanilla movement input is processed. */
    public void beforeTick(MinecraftClient mc) {
        if (!isEnabled()) { releaseKeys(); return; }

        ClientPlayerEntity player = mc.player;
        if (player == null || mc.world == null || mc.interactionManager == null
                || mc.currentScreen != null || Freecam.active()
                || player.isSpectator() || player.hasVehicle()
                || player.isTouchingWater() || player.isClimbing()
                || player.getAbilities().flying) {
            stop();
            return;
        }

        if (retreating) {
            retreatSafely(mc, player);
            return;
        }
        if (!(player.getMainHandStack().getItem() instanceof BlockItem)
                || player.getMainHandStack().isEmpty()) {
            if (stopWhenBlocksEnd.get()) beginEmptyRetreat(mc, player);
            else stop();
            return;
        }

        if (gapWarningCooldown > 0) gapWarningCooldown--;
        if (warnAboutGaps.get()) warnIfGapAhead(mc, player);
        if (placeCooldown > 0) placeCooldown--;
        int selectedStyle = style.get();
        boolean backwards = selectedStyle == 3;
        boolean diagonal = selectedStyle == 2;

        forceKey(mc.options.forwardKey, !backwards);
        forceKey(mc.options.backKey, backwards);

        // A diagonal camera angle already makes W travel diagonally. Do not alternate
        // A/D: that creates a left-right zigzag instead of a stable diagonal line.
        if (diagonal) {
            releaseKey(mc.options.leftKey);
            releaseKey(mc.options.rightKey);
        } else {
            releaseKey(mc.options.leftKey);
            releaseKey(mc.options.rightKey);
            diagonalAxisCount = 0;
            diagonalAxisIndex = 0;
        }

        Direction placeDirection;
        if (diagonal) {
            Direction[] axes = diagonalAxes(player.getYaw());
            placeDirection = axes[diagonalAxisIndex];
        } else {
            placeDirection = directionFromYaw(player.getYaw());
            if (backwards) placeDirection = placeDirection.getOpposite();
        }

        boolean placed = false;
        if (placeCooldown <= 0) {
            placed = placeNextBlock(mc, player, placeDirection);
            if (placed) {
                placeCooldown = Math.max(0, (int) placeDelay.get() - 1);
                if (diagonal) {
                    diagonalAxisCount++;
                    if (diagonalAxisCount >= Math.max(1, (int) diagonalSwitch.get())) {
                        diagonalAxisCount = 0;
                        diagonalAxisIndex = 1 - diagonalAxisIndex;
                    }
                }
            }
        }

        if (selectedStyle == 1 && placed) sneakTicksRemaining = (int) ninjaSneakTicks.get();
        if (selectedStyle == 1 && sneakTicksRemaining > 0) {
            forceKey(mc.options.sneakKey, true);
            sneakTicksRemaining--;
        } else {
            releaseKey(mc.options.sneakKey);
            if (selectedStyle != 1) sneakTicksRemaining = 0;
        }

        if (autoSprint.get() && !backwards && !player.isUsingItem() && !player.isSneaking()) {
            forceKey(mc.options.sprintKey, true);
        } else releaseKey(mc.options.sprintKey);

        updateJump(mc, player);
    }

    @Override protected void onDisable() { stop(); }
    @Override public void onNoWorld(MinecraftClient mc) { stop(); }

    private void beginEmptyRetreat(MinecraftClient mc, ClientPlayerEntity player) {
        if (!hasSupportBehind(mc, player)) {
            setEnabled(false);
            return;
        }
        retreating = true;
        retreatTicksRemaining = (int) retreatTicksSetting.get();
        releaseKey(mc.options.forwardKey);
        releaseKey(mc.options.sprintKey);
        releaseKey(mc.options.leftKey);
        releaseKey(mc.options.rightKey);
        forceKey(mc.options.backKey, true);
    }

    private void retreatSafely(MinecraftClient mc, ClientPlayerEntity player) {
        if (retreatTicksRemaining <= 0 || !hasSupportBehind(mc, player)) {
            setEnabled(false);
            return;
        }
        releaseKey(mc.options.forwardKey);
        releaseKey(mc.options.sprintKey);
        releaseKey(mc.options.leftKey);
        releaseKey(mc.options.rightKey);
        forceKey(mc.options.backKey, true);
        retreatTicksRemaining--;
    }

    private boolean hasSupportBehind(MinecraftClient mc, ClientPlayerEntity player) {
        double radians = Math.toRadians(player.getYaw());
        double x = player.getX() + Math.sin(radians) * 0.8;
        double z = player.getZ() - Math.cos(radians) * 0.8;
        BlockPos behind = BlockPos.ofFloored(x, player.getY() - 1.0, z);
        return mc.world.getBlockState(behind).isSolidBlock(mc.world, behind);
    }

    private void warnIfGapAhead(MinecraftClient mc, ClientPlayerEntity player) {
        if (gapWarningCooldown > 0) return;
        double radians = Math.toRadians(player.getYaw());
        double dx = -Math.sin(radians);
        double dz = Math.cos(radians);
        int floorY = player.getBlockPos().getY() - 1;
        int distance = (int) gapScanDistance.get();
        for (int step = 2; step <= distance; step++) {
            BlockPos ahead = BlockPos.ofFloored(player.getX() + dx * step, floorY,
                    player.getZ() + dz * step);
            if (!mc.world.getBlockState(ahead).isSolidBlock(mc.world, ahead)) {
                player.sendMessage(Text.literal("⚠ СТОП! Впереди возможен разрыв моста").formatted(Formatting.RED), true);
                gapWarningCooldown = 30;
                return;
            }
        }
    }

    private boolean placeNextBlock(MinecraftClient mc, ClientPlayerEntity player, Direction direction) {
        BlockPos support = BlockPos.ofFloored(player.getX(), player.getY(), player.getZ()).down();
        BlockState state = mc.world.getBlockState(support);
        if (!state.isSolidBlock(mc.world, support)) return false;

        BlockPos target = support.offset(direction);
        if (!mc.world.getBlockState(target).isReplaceable()) return false;

        Vec3d hitPos = Vec3d.ofCenter(support).add(
                direction.getOffsetX() * 0.5,
                direction.getOffsetY() * 0.5,
                direction.getOffsetZ() * 0.5);
        BlockHitResult hit = new BlockHitResult(hitPos, direction, support, false);
        var result = mc.interactionManager.interactBlock(player, Hand.MAIN_HAND, hit);
        if (!result.isAccepted()) return false;
        player.swingHand(Hand.MAIN_HAND);
        return true;
    }

    private Direction[] diagonalAxes(float yaw) {
        double radians = Math.toRadians(yaw);
        double forwardX = -Math.sin(radians);
        double forwardZ = Math.cos(radians);
        Direction xAxis = forwardX < 0 ? Direction.WEST : Direction.EAST;
        Direction zAxis = forwardZ < 0 ? Direction.NORTH : Direction.SOUTH;
        // A true diagonal needs both horizontal components; choose the stronger axis first.
        return Math.abs(forwardX) >= Math.abs(forwardZ)
                ? new Direction[]{xAxis, zAxis}
                : new Direction[]{zAxis, xAxis};
    }

    private void updateJump(MinecraftClient mc, ClientPlayerEntity player) {
        int interval = (int) jumpEveryBlocks.get();
        if (interval <= 0) {
            releaseKey(mc.options.jumpKey);
            crossedBlocks = 0;
            jumpPending = false;
            lastX = lastZ = Integer.MIN_VALUE;
            return;
        }
        BlockPos current = player.getBlockPos();
        int x = current.getX(), z = current.getZ();
        if (lastX == Integer.MIN_VALUE) { lastX = x; lastZ = z; }
        else if (x != lastX || z != lastZ) { crossedBlocks++; lastX = x; lastZ = z; }
        if (crossedBlocks >= interval) jumpPending = true;
        if (jumpPending && player.isOnGround()) {
            forceKey(mc.options.jumpKey, true);
            crossedBlocks = 0;
            jumpPending = false;
        } else releaseKey(mc.options.jumpKey);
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
        } else key.setPressed(pressed);
    }

    private void releaseKey(KeyBinding key) {
        Boolean original = forcedKeys.remove(key);
        if (original != null) key.setPressed(original);
    }

    private void releaseKeys() {
        for (Map.Entry<KeyBinding, Boolean> entry : forcedKeys.entrySet())
            entry.getKey().setPressed(entry.getValue());
        forcedKeys.clear();
    }

    private void stop() {
        releaseKeys();
        placeCooldown = diagonalAxisCount = diagonalAxisIndex = sneakTicksRemaining = crossedBlocks = 0;
        lastX = lastZ = Integer.MIN_VALUE;
        jumpPending = false;
        retreating = false;
        retreatTicksRemaining = 0;
        gapWarningCooldown = 0;
    }
}