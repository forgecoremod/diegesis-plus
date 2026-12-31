package com.forgecore.diegesisplus.mixin.delight;

import com.forgecore.diegesisplus.DiegesisPlusConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "com.pockyl.handson_delight.HandsOnConfig", remap = false)
public abstract class DelightConfigMixin {

    @Inject(method = "recipeBook", at = @At("HEAD"), cancellable = true, require = 0)
    private static void diegesisplus$toggleDelightBook(CallbackInfoReturnable<Boolean> cir) {
        if (!DiegesisPlusConfig.shouldShowRecipeBook()) {
            cir.setReturnValue(false);
        }
    }
}
