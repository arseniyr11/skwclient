package dev.wrench.island.module;

import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

import java.util.List;

/**
 * Result of one arrow simulation. {@code side} and {@code faceBox} are null for entity hits and misses;
 * {@code boxes} holds the outline boxes to draw (block shape parts, or the entity hitbox).
 */
public record Trajectory(List<Vec3d> points, boolean entityHit, Vec3d hitPos, Direction side, List<Box> boxes, Box faceBox) {}
