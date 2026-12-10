package dev.wrench.island.mixin;

import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Lives in the optional mixin config; FastPlace reports and disables itself if this was not applied. */
@Mixin(MinecraftClient.class)
public interface MinecraftClientAccessor {
    @Accessor("itemUseCooldown")
    int wrench$getItemUseCooldown();

    @Accessor("itemUseCooldown")
    void wrench$setItemUseCooldown(int value);
}
