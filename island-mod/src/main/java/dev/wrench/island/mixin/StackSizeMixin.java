package dev.wrench.island.mixin;

import dev.wrench.island.module.StackSize;
import net.minecraft.item.Item;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Item.class)
public abstract class StackSizeMixin {
    @Inject(method = "getMaxCount", at = @At("RETURN"), cancellable = true)
    private void wrench$stackSize(CallbackInfoReturnable<Integer> cir) {
        int adjusted = StackSize.applyConfiguredMax(cir.getReturnValue());
        if (adjusted != cir.getReturnValue()) cir.setReturnValue(adjusted);
    }
}
