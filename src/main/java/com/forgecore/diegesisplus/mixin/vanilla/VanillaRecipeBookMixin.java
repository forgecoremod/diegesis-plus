package com.forgecore.diegesisplus.mixin.vanilla;

import com.forgecore.diegesisplus.CameraOffsetHelper;
import com.forgecore.diegesisplus.DiegesisPlusConfig;
import com.forgecore.diegesisplus.RecipeBookPinHelper;
import com.pockyl.diegesis.api.client.NodeView;
import com.pockyl.diegesis.api.client.StationView;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

@Pseudo
@Mixin(targets = "com.pockyl.handson_vanilla.client.RecipeBook", remap = false)
public abstract class VanillaRecipeBookMixin {
    @Shadow
    private StationView station;

    @Shadow
    private float open;

    @Inject(method = "frame", at = @At("HEAD"), require = 0)
    private void diegesisplus$prepareVanillaBook(StationView view, float dt, CallbackInfo ci) {
        RecipeBookPinHelper.prepareBookFrame(this, view);
    }

    @Redirect(method = "frame", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;sin(F)F"), require = 0)
    private float diegesisplus$freezeVanillaBookSin(float value) {
        return DiegesisPlusConfig.BOOK_MOTION.get() ? Mth.sin(value) : 0.0F;
    }

    @Redirect(method = "frame", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;cos(F)F"), require = 0)
    private float diegesisplus$freezeVanillaBookCos(float value) {
        return DiegesisPlusConfig.BOOK_MOTION.get() ? Mth.cos(value) : 0.0F;
    }

    @Inject(method = "home", at = @At("HEAD"), cancellable = true, require = 0)
    private void diegesisplus$mirrorVanillaHome(NodeView node, CallbackInfoReturnable<Vector3f> cir) {
        Vector3f pos = CameraOffsetHelper.bookHomePosition(station, node, open);
        if (pos != null) {
            cir.setReturnValue(pos);
        }
    }

    @Inject(method = "onScene", at = @At("HEAD"), cancellable = true, require = 0)
    private static void diegesisplus$mirrorVanillaOnScene(NodeView node, float x, float y, CallbackInfoReturnable<Vector3f> cir) {
        Vector3f moved = CameraOffsetHelper.bookOnScene(node, x, y);
        if (moved != null) {
            cir.setReturnValue(moved);
        }
    }

    @Inject(method = "onScreen", at = @At("HEAD"), cancellable = true, require = 0)
    private static void diegesisplus$mirrorVanillaOnScreen(StationView view, NodeView node, Vector3f origin, CallbackInfoReturnable<float[]> cir) {
        float[] corners = CameraOffsetHelper.bookOnScreen(view, node, origin);
        if (corners != null) {
            cir.setReturnValue(corners);
        }
    }

    @Inject(method = "facing", at = @At("RETURN"), cancellable = true, require = 0)
    private void diegesisplus$mirrorVanillaFacing(StationView view, NodeView node, Vector3f move, CallbackInfoReturnable<Quaternionf> cir) {
        Quaternionf adjusted = CameraOffsetHelper.applyBookMirrorFacing(view, node, open, cir.getReturnValue());
        if (adjusted != null) {
            cir.setReturnValue(adjusted);
        }
    }

    @ModifyArgs(
            method = "frame",
            at = @At(value = "INVOKE", target = "Lcom/pockyl/diegesis/api/client/NodeView;moveTo(FFFF)V"),
            require = 0
    )
    private void diegesisplus$offsetVanillaBook(Args args) {
        float[] offset = CameraOffsetHelper.bookSceneOffset(station, open);
        if (offset != null) {
            float x = args.get(0);
            float y = args.get(1);
            float z = args.get(2);
            args.set(0, x + offset[0]);
            args.set(1, y + offset[1]);
            args.set(2, z + offset[2]);
        }
    }

    @Inject(method = "rightShown", at = @At("HEAD"), cancellable = true, require = 0)
    private void diegesisplus$pinVanillaRightPage(CallbackInfoReturnable<Object> cir) {
        if (DiegesisPlusConfig.PINNED_RECIPES.get()) {
            Object pinned = RecipeBookPinHelper.getPinned(this);
            if (pinned != null) {
                cir.setReturnValue(pinned);
            }
        }
    }

    @Inject(method = "lay", at = @At("HEAD"), cancellable = true, require = 0)
    private void diegesisplus$pinBeforeCraft(StationView view, @Coerce Object entry, CallbackInfo ci) {
        if (RecipeBookPinHelper.handleVanillaClick(this, entry)) {
            ci.cancel();
        }
    }

    @Inject(method = "click", at = @At("HEAD"), cancellable = true, require = 0)
    private void diegesisplus$handleVanillaIngredientClick(StationView view, int button, CallbackInfo ci) {
        if (RecipeBookPinHelper.handleBookClick(this, view, button)) {
            ci.cancel();
        }
    }

    @Inject(method = "scroll", at = @At("HEAD"), cancellable = true, require = 0)
    private void diegesisplus$smoothVanillaScroll(double amount, CallbackInfoReturnable<Boolean> cir) {
        if (RecipeBookPinHelper.handleScroll(this, amount)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "frame", at = @At("TAIL"), require = 0)
    private void diegesisplus$trackVanillaHover(StationView view, float dt, CallbackInfo ci) {
        RecipeBookPinHelper.updateHover(this, view, dt, false);
        CameraOffsetHelper.endBookFrame();
    }
}
