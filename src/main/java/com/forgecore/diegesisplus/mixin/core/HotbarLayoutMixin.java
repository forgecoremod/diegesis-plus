package com.forgecore.diegesisplus.mixin.core;

import com.forgecore.diegesisplus.CameraOffsetHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "com.pockyl.diegesis.impl.client.focus.HotbarLayout", remap = false)
public abstract class HotbarLayoutMixin {

    @Inject(method = "width", at = @At("RETURN"), cancellable = true, require = 0)
    private static void diegesisplus$shiftHotbar(CallbackInfoReturnable<Integer> cir) {
        int offset = CameraOffsetHelper.hotbarCurrentOffsetPx();
        if (offset != 0) {
            cir.setReturnValue(cir.getReturnValue() + offset * 2);
        }
    }
}
