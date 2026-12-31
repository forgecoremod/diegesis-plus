package com.forgecore.diegesisplus.mixin.core;

import com.forgecore.diegesisplus.CameraOffsetHelper;
import com.forgecore.diegesisplus.DiegesisPlusConfig;
import com.pockyl.diegesis.api.scene.CameraRig;
import com.pockyl.diegesis.api.scene.InterfaceOptions;
import com.pockyl.diegesis.impl.client.ClientStation;
import com.pockyl.diegesis.impl.client.focus.FocusController;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

@Mixin(value = FocusController.class, remap = false)
public abstract class FocusControllerMixin {
    @Shadow
    private ClientStation station;

    @Shadow
    private float progress;

    @Shadow
    public abstract CameraRig rig();

    @Shadow
    public abstract InterfaceOptions options();

    @Shadow
    public abstract boolean isActive();

    @Shadow
    public abstract boolean isExiting();

    @Unique
    private static boolean diegesisplus$reflectChecked;
    @Unique
    private static Field diegesisplus$savedHideGuiField;
    @Unique
    private static Method diegesisplus$hudResetMethod;
    @Unique
    private static Method diegesisplus$hudOutAtOnceMethod;

    @Unique
    private boolean diegesisplus$wasExiting;

    @Unique
    private static void diegesisplus$ensureReflect() {
        if (diegesisplus$reflectChecked) {
            return;
        }
        diegesisplus$reflectChecked = true;
        try {
            diegesisplus$savedHideGuiField = FocusController.class.getDeclaredField("savedHideGui");
            diegesisplus$savedHideGuiField.setAccessible(true);
        } catch (ReflectiveOperationException ignored) {
        }
        try {
            Class<?> hudSlide = Class.forName("com.pockyl.diegesis.impl.client.hud.HudSlide");
            diegesisplus$hudResetMethod = hudSlide.getMethod("reset");
            diegesisplus$hudOutAtOnceMethod = hudSlide.getMethod("outAtOnce");
        } catch (ReflectiveOperationException ignored) {
        }
    }

    @Unique
    private static void diegesisplus$resetHudSlide() {
        diegesisplus$ensureReflect();
        if (diegesisplus$hudResetMethod != null) {
            try {
                diegesisplus$hudResetMethod.invoke(null);
            } catch (ReflectiveOperationException ignored) {
            }
        }
    }

    @Unique
    private static void diegesisplus$hideHudInstant() {
        diegesisplus$ensureReflect();
        if (diegesisplus$hudOutAtOnceMethod != null) {
            try {
                diegesisplus$hudOutAtOnceMethod.invoke(null);
            } catch (ReflectiveOperationException ignored) {
            }
        }
    }

    @Unique
    private boolean diegesisplus$savedHideGui() {
        diegesisplus$ensureReflect();
        if (diegesisplus$savedHideGuiField != null) {
            try {
                return diegesisplus$savedHideGuiField.getBoolean(this);
            } catch (ReflectiveOperationException ignored) {
            }
        }
        return false;
    }

    @Inject(method = "frame", at = @At("HEAD"), require = 0)
    private void diegesisplus$trackExitingHead(CallbackInfo ci) {
        diegesisplus$wasExiting = isExiting();
    }

    @Inject(method = "frame", at = @At("RETURN"), require = 0)
    private void diegesisplus$syncHudOnExitComplete(CallbackInfo ci) {
        if (diegesisplus$wasExiting && !isActive()) {
            diegesisplus$resetHudSlide();
            Minecraft.getInstance().options.hideGui = diegesisplus$savedHideGui();
            CameraOffsetHelper.clearBookTransform();
        }
    }

    @Redirect(
            method = "frame",
            at = @At(value = "INVOKE", target = "Lcom/pockyl/diegesis/api/scene/CameraRig;transition()F"),
            require = 0
    )
    private float diegesisplus$scaleTransitionDuration(CameraRig rig) {
        return rig.transition() * DiegesisPlusConfig.transitionMultiplier();
    }

    @ModifyVariable(method = "goOver", at = @At("HEAD"), argsOnly = true, require = 0)
    private float diegesisplus$scaleNeighborFlight(float seconds) {
        return seconds * DiegesisPlusConfig.transitionMultiplier();
    }

    @Inject(method = "begin", at = @At("TAIL"), require = 0)
    private void diegesisplus$instantEnter(ClientStation target, boolean awaitServer, CallbackInfo ci) {
        if (DiegesisPlusConfig.TRANSITION_MODE.get() == DiegesisPlusConfig.TransitionMode.INSTANT) {
            progress = 1.0F;
            if (options().hideHud()) {
                Minecraft.getInstance().options.hideGui = true;
                diegesisplus$hideHudInstant();
            }
        }
    }

    @Inject(method = "goOver", at = @At("TAIL"), require = 0)
    private void diegesisplus$instantNeighbor(ClientStation target, boolean awaitServer, float seconds, CallbackInfo ci) {
        if (DiegesisPlusConfig.TRANSITION_MODE.get() == DiegesisPlusConfig.TransitionMode.INSTANT) {
            progress = 1.0F;
        }
    }

    @Inject(method = "exit", at = @At("TAIL"), require = 0)
    private void diegesisplus$instantExit(boolean tellServer, CallbackInfo ci) {
        if (DiegesisPlusConfig.TRANSITION_MODE.get() == DiegesisPlusConfig.TransitionMode.INSTANT) {
            progress = 0.0F;
            diegesisplus$resetHudSlide();
            Minecraft.getInstance().options.hideGui = diegesisplus$savedHideGui();
        }
    }

    @Inject(method = "rigPose", at = @At("RETURN"), cancellable = true, require = 0)
    private void diegesisplus$offsetCameraPose(CallbackInfoReturnable<FocusController.CameraPose> cir) {
        FocusController.CameraPose pose = cir.getReturnValue();
        if (pose == null || station == null) {
            CameraOffsetHelper.clearBookTransform();
            return;
        }
        double shift = CameraOffsetHelper.cameraShiftBlocks(station, rig(), pose.position());
        double rad = Math.toRadians(pose.yaw());
        Vec3 camRight = new Vec3(-Math.cos(rad), 0.0, -Math.sin(rad));
        Vec3 worldDelta = camRight.scale(shift);

        CameraOffsetHelper.updateBookTransform(station, pose.position(), camRight, worldDelta);

        if (shift != 0.0) {
            cir.setReturnValue(new FocusController.CameraPose(
                    pose.position().add(worldDelta),
                    pose.yaw(),
                    pose.pitch()
            ));
        }
    }
}
