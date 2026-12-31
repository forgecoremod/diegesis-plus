package com.forgecore.diegesisplus.mixin.vanilla;

import com.forgecore.diegesisplus.RecipeBookPinHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "com.pockyl.handson_vanilla.BookMath", remap = false)
public abstract class VanillaBookMathMixin {
    @Inject(method = "matches", at = @At("HEAD"), cancellable = true, require = 0)
    private static void diegesisplus$matchVanillaUses(String query, String name, String key, CallbackInfoReturnable<Boolean> cir) {
        Boolean matched = RecipeBookPinHelper.matchUsesQuery(query, key);
        if (matched != null) {
            cir.setReturnValue(matched);
        }
    }
}
