package com.forgecore.diegesisplus.mixin.vanilla;

import com.forgecore.diegesisplus.CameraOffsetHelper;
import com.forgecore.diegesisplus.DiegesisPlusConfig;
import com.pockyl.diegesis.api.client.StationView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "com.pockyl.handson_vanilla.client.StationHover", remap = false)
public abstract class StationHoverMixin {

    @Inject(method = "showsViewers", at = @At("HEAD"), cancellable = true, require = 0)
    private static void diegesisplus$toggleJei(StationView view, CallbackInfoReturnable<Boolean> cir) {
        if (!DiegesisPlusConfig.shouldShowJei()) {
            cir.setReturnValue(false);
            return;
        }
        String ns = view.type().id().getNamespace();
        if ("handson_delight".equals(ns) || "handson_letsdo".equals(ns)) {
            cir.setReturnValue(true);
        }
    }

    @ModifyConstant(method = "rightEdge", constant = @Constant(floatValue = 92.0F), require = 0)
    private static float diegesisplus$expandJeiSpace(float original) {
        return original + CameraOffsetHelper.hotbarTargetOffsetPx();
    }
}
