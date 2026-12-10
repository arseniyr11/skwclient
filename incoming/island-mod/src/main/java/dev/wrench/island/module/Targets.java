package dev.wrench.island.module;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

final class Targets {
    private Targets() {}

    static boolean valid(MinecraftClient mc, Entity e, boolean players, boolean hostiles, boolean passives, boolean invisible) {
        if (e == mc.player || !(e instanceof LivingEntity le) || !le.isAlive()) return false;
        if (e instanceof ArmorStandEntity || e.isSpectator()) return false;
        if (!invisible && e.isInvisible()) return false;
        if (e instanceof PlayerEntity) return players;
        if (e instanceof Monster) return hostiles;
        return passives;
    }

    static Vec3d closestPoint(Box b, Vec3d p) {
        return new Vec3d(
                MathHelper.clamp(p.x, b.minX, b.maxX),
                MathHelper.clamp(p.y, b.minY, b.maxY),
                MathHelper.clamp(p.z, b.minZ, b.maxZ));
    }
}
