package dev.wrench.island.mixin;

import dev.wrench.island.module.NoSlow;
import net.minecraft.client.network.ClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Lives in the optional mixin config: if the target is missing the game still starts and NoSlow does nothing. */
@Mixin(ClientPlayerEntity.class)
public abstract class NoSlowMixin {
    @Inject(method = "getActiveItemSpeedMultiplier", at = @At("RETURN"), cancellable = true, require = 0)
    private void wrench$noslow(CallbackInfoReturnable<Float> cir) {
        if (NoSlow.active()) cir.setReturnValue(NoSlow.apply(cir.getReturnValueF()));
    }
}
