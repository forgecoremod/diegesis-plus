package com.forgecore.diegesisplus.mixin.vanilla;

import com.forgecore.diegesisplus.CameraOffsetHelper;
import com.pockyl.diegesis.api.client.StationView;
import org.joml.Vector2f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

@Pseudo
@Mixin(targets = "com.pockyl.handson_vanilla.client.FinalShot", remap = false)
public abstract class FinalShotMixin {

    @Inject(method = "toScreen", at = @At("RETURN"), cancellable = true, require = 0)
    private static void diegesisplus$shiftPredictedScreen(
            StationView view, float x, float y, float z, CallbackInfoReturnable<Optional<Vector2f>> cir
    ) {
        float shift = CameraOffsetHelper.predictedBlockShiftPx(view);
        if (shift != 0.0F && cir.getReturnValue().isPresent()) {
            Vector2f point = cir.getReturnValue().get();
            cir.setReturnValue(Optional.of(new Vector2f(point.x + shift, point.y)));
        }
    }
}
