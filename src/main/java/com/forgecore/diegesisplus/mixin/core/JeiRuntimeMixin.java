package com.forgecore.diegesisplus.mixin.core;

import com.forgecore.diegesisplus.JeiBridge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "mezz.jei.library.runtime.JeiRuntime", remap = false)
public abstract class JeiRuntimeMixin {
    @Inject(method = "<init>", at = @At("TAIL"), require = 0)
    private void diegesisplus$captureJeiRuntime(CallbackInfo ci) {
        JeiBridge.captureJeiRuntime(this);
    }
}
