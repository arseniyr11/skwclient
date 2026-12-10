package dev.wrench.island.module;

import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;

import java.util.List;

/**
 * Result of one projectile simulation. For a block hit {@code side}, {@code blockPos} and {@code blockShape}
 * (the outline shape in block-local coordinates) are set; for an entity hit {@code entityBox} is set;
 * a miss has none of them.
 */
public record Trajectory(List<Vec3d> points, boolean entityHit, Vec3d hitPos, Direction side,
                         BlockPos blockPos, VoxelShape blockShape, Box entityBox) {}
