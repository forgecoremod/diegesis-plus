package com.forgecore.diegesisplus.mixin.core;

import com.forgecore.diegesisplus.CameraLiveOverlay;
import com.forgecore.diegesisplus.CameraOffsetHelper;
import com.forgecore.diegesisplus.RecipeBookPinHelper;
import com.pockyl.diegesis.impl.client.focus.FocusScreen;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = FocusScreen.class, remap = false)
public abstract class FocusScreenMixin {
    @Shadow
    private static int panelLeft;

    @Shadow
    private static int panelWidth;

    @Shadow
    private static boolean takesKeys() {
        return false;
    }

    @Inject(method = "layout", at = @At("TAIL"), require = 0)
    private void diegesisplus$shiftClassicPanel(CallbackInfo ci) {
        int offset = CameraOffsetHelper.hotbarCurrentOffsetPx();
        if (offset == 0 || panelLeft == Integer.MIN_VALUE) {
            return;
        }
        int screenWidth = ((Screen) (Object) this).width;
        if (panelLeft == (screenWidth - panelWidth) / 2) {
            panelLeft = Mth.clamp(panelLeft + offset, 4, Math.max(4, screenWidth - panelWidth - 4));
        }
    }

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true, require = 0)
    private void diegesisplus$handleCameraKeys(int keyCode, int scanCode, int modifiers, CallbackInfoReturnable<Boolean> cir) {
        if (!takesKeys() && !RecipeBookPinHelper.isFocusedBookTyping() && CameraLiveOverlay.handleKey(keyCode, scanCode)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true, require = 0)
    private void diegesisplus$handleCameraBarClick(double mouseX, double mouseY, int button, CallbackInfoReturnable<Boolean> cir) {
        Screen self = (Screen) (Object) this;
        if (CameraLiveOverlay.mouseClicked(mouseX, mouseY, button, self.width)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "render", at = @At("TAIL"), require = 0)
    private void diegesisplus$renderOverlays(GuiGraphics graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        Screen self = (Screen) (Object) this;
        RecipeBookPinHelper.renderHoverHint(graphics, self.width, self.height);
        CameraLiveOverlay.render(graphics, mouseX, mouseY, self.width);
    }

    @Inject(method = "removed", at = @At("TAIL"), require = 0)
    private void diegesisplus$clearOverlaysOnClose(CallbackInfo ci) {
        RecipeBookPinHelper.onFocusScreenClosed();
        CameraLiveOverlay.close();
    }
}
