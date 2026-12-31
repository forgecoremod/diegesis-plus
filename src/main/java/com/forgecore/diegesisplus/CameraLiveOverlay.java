package com.forgecore.diegesisplus;

import com.pockyl.diegesis.impl.client.ClientStation;
import com.pockyl.diegesis.impl.client.focus.FocusController;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

public final class CameraLiveOverlay {
    private static final long TOAST_NANOS = 1_800_000_000L;
    private static final int BAR_Y = 8;
    private static final int BTN_H = 16;
    private static final int PAD = 4;
    private static final int GAP = 3;

    private static boolean open;
    private static Component toastText;
    private static long toastUntilNanos;

    private record Chip(String id, Component label, int x, int y, int w, int h, boolean active, boolean enabled) {
        boolean hit(double mx, double my) {
            return enabled && mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    private CameraLiveOverlay() {
    }

    public static void close() {
        open = false;
        toastText = null;
    }

    private static boolean hasAnythingToEdit() {
        ClientStation station = FocusController.get().station();
        if (station == null) {
            return false;
        }
        boolean canOffset = CameraOffsetHelper.canLiveShiftOffset(station);
        boolean hasBook = DiegesisPlusConfig.shouldShowRecipeBook() && CameraOffsetHelper.hasBookNode(station);
        return canOffset || hasBook;
    }

    public static boolean handleKey(int keyCode, int scanCode) {
        if (DiegesisPlus.matchesCameraEditKey(keyCode, scanCode)) {
            if (!hasAnythingToEdit()) {
                close();
                return false;
            }
            open = !open;
            toastText = null;
            clickSound();
            return true;
        }
        if (open && keyCode == GLFW.GLFW_KEY_ESCAPE) {
            close();
            return true;
        }
        if (!Screen.hasAltDown()) {
            return false;
        }
        ClientStation station = FocusController.get().station();
        boolean canSide = CameraOffsetHelper.canLiveShiftSide(station);
        boolean canOffset = CameraOffsetHelper.canLiveShiftOffset(station);
        if (!canSide && !canOffset) {
            return false;
        }
        return switch (keyCode) {
            case GLFW.GLFW_KEY_LEFT -> {
                if (!canSide) {
                    yield false;
                }
                DiegesisPlusConfig.setBookSide(DiegesisPlusConfig.Side.LEFT);
                showStatusToast(true);
                clickSound();
                yield true;
            }
            case GLFW.GLFW_KEY_RIGHT -> {
                if (!canSide) {
                    yield false;
                }
                DiegesisPlusConfig.setBookSide(DiegesisPlusConfig.Side.RIGHT);
                showStatusToast(true);
                clickSound();
                yield true;
            }
            case GLFW.GLFW_KEY_UP -> {
                DiegesisPlusConfig.adjustCameraOffset(2);
                showStatusToast(canSide);
                clickSound();
                yield true;
            }
            case GLFW.GLFW_KEY_DOWN -> {
                DiegesisPlusConfig.adjustCameraOffset(-2);
                showStatusToast(canSide);
                clickSound();
                yield true;
            }
            case GLFW.GLFW_KEY_R -> {
                if (canSide) {
                    DiegesisPlusConfig.setBookSide(DiegesisPlusConfig.Side.RIGHT);
                }
                DiegesisPlusConfig.setCameraOffset(13);
                showStatusToast(canSide);
                clickSound();
                yield true;
            }
            default -> false;
        };
    }

    private static void showStatusToast(boolean withSide) {
        if (open) {
            return;
        }
        toastText = withSide
                ? Component.translatable("overlay.diegesisplus.camera_status", sideName(DiegesisPlusConfig.BOOK_SIDE.get()), DiegesisPlusConfig.CAMERA_OFFSET.get())
                : Component.translatable("overlay.diegesisplus.offset_status", DiegesisPlusConfig.CAMERA_OFFSET.get());
        toastUntilNanos = Util.getNanos() + TOAST_NANOS;
    }

    private static Component sideName(DiegesisPlusConfig.Side side) {
        return Component.translatable(side == DiegesisPlusConfig.Side.LEFT
                ? "screen.diegesisplus.camera_side.left"
                : "screen.diegesisplus.camera_side.right");
    }

    private static List<Chip> buildChips(int screenWidth) {
        ClientStation station = FocusController.get().station();
        if (station == null) {
            return List.of();
        }
        Font font = Minecraft.getInstance().font;
        boolean canSide = CameraOffsetHelper.canLiveShiftSide(station);
        boolean canOffset = CameraOffsetHelper.canLiveShiftOffset(station);
        boolean hasBook = DiegesisPlusConfig.shouldShowRecipeBook() && CameraOffsetHelper.hasBookNode(station);

        record RawChip(String id, Component label, boolean active, boolean enabled, int minW) {
        }

        List<RawChip> raw = new ArrayList<>();
        if (canSide) {
            DiegesisPlusConfig.Side currentSide = DiegesisPlusConfig.BOOK_SIDE.get();
            raw.add(new RawChip("left", sideName(DiegesisPlusConfig.Side.LEFT), currentSide == DiegesisPlusConfig.Side.LEFT, true, 0));
            raw.add(new RawChip("right", sideName(DiegesisPlusConfig.Side.RIGHT), currentSide == DiegesisPlusConfig.Side.RIGHT, true, 0));
        }
        if (canOffset) {
            raw.add(new RawChip("minus", Component.literal("-"), false, DiegesisPlusConfig.CAMERA_OFFSET.get() > 0, 14));
            raw.add(new RawChip("val", Component.literal(DiegesisPlusConfig.CAMERA_OFFSET.get() + "%"), false, false, 26));
            raw.add(new RawChip("plus", Component.literal("+"), false, DiegesisPlusConfig.CAMERA_OFFSET.get() < 25, 14));
        }
        if (hasBook) {
            boolean bookMotion = DiegesisPlusConfig.BOOK_MOTION.get();
            boolean bookInstant = DiegesisPlusConfig.BOOK_INSTANT_OPEN.get();
            raw.add(new RawChip("book", Component.translatable(bookMotion ? "overlay.diegesisplus.book_float" : "overlay.diegesisplus.book_still"), !bookMotion, true, 0));
            raw.add(new RawChip("open", Component.translatable(bookInstant ? "overlay.diegesisplus.book_open_instant" : "overlay.diegesisplus.book_open_anim"), bookInstant, true, 0));
        }
        if (raw.isEmpty()) {
            return List.of();
        }
        raw.add(new RawChip("close", Component.literal("x"), false, true, 14));

        int[] widths = new int[raw.size()];
        int totalW = PAD * 2 + GAP * (raw.size() - 1);
        for (int i = 0; i < raw.size(); i++) {
            RawChip r = raw.get(i);
            widths[i] = Math.max(r.minW, font.width(r.label) + 8);
            totalW += widths[i];
        }

        int x = (screenWidth - totalW) / 2 + PAD;
        int y = BAR_Y + PAD;
        List<Chip> result = new ArrayList<>(raw.size());
        for (int i = 0; i < raw.size(); i++) {
            RawChip r = raw.get(i);
            result.add(new Chip(r.id, r.label, x, y, widths[i], BTN_H, r.active, r.enabled));
            x += widths[i] + GAP;
        }
        return result;
    }

    public static boolean mouseClicked(double mouseX, double mouseY, int button, int screenWidth) {
        if (!open || button != 0) {
            return false;
        }
        List<Chip> chips = buildChips(screenWidth);
        if (chips.isEmpty()) {
            close();
            return false;
        }
        int barLeft = chips.get(0).x - PAD;
        int barRight = chips.get(chips.size() - 1).x + chips.get(chips.size() - 1).w + PAD;
        int barTop = BAR_Y;
        int barBottom = BAR_Y + BTN_H + PAD * 2;
        if (mouseX < barLeft || mouseX >= barRight || mouseY < barTop || mouseY >= barBottom) {
            return false;
        }
        for (Chip chip : chips) {
            if (!chip.hit(mouseX, mouseY)) {
                continue;
            }
            switch (chip.id) {
                case "left" -> DiegesisPlusConfig.setBookSide(DiegesisPlusConfig.Side.LEFT);
                case "right" -> DiegesisPlusConfig.setBookSide(DiegesisPlusConfig.Side.RIGHT);
                case "minus" -> DiegesisPlusConfig.adjustCameraOffset(-2);
                case "plus" -> DiegesisPlusConfig.adjustCameraOffset(2);
                case "book" -> DiegesisPlusConfig.toggleBookMotion();
                case "open" -> DiegesisPlusConfig.toggleBookInstantOpen();
                case "close" -> close();
            }
            clickSound();
            return true;
        }
        return true;
    }

    public static void render(GuiGraphics graphics, int mouseX, int mouseY, int screenWidth) {
        Font font = Minecraft.getInstance().font;
        if (open) {
            List<Chip> chips = buildChips(screenWidth);
            if (chips.isEmpty()) {
                close();
                return;
            }
            int barLeft = chips.get(0).x - PAD;
            int barRight = chips.get(chips.size() - 1).x + chips.get(chips.size() - 1).w + PAD;
            int barTop = BAR_Y;
            int barBottom = BAR_Y + BTN_H + PAD * 2;

            graphics.pose().pushPose();
            graphics.pose().translate(0.0F, 0.0F, 420.0F);
            graphics.fill(barLeft, barTop, barRight, barBottom, 0xCC141414);
            graphics.renderOutline(barLeft, barTop, barRight - barLeft, barBottom - barTop, 0xFF3E3E3E);

            for (Chip chip : chips) {
                boolean hover = chip.hit(mouseX, mouseY);
                if ("val".equals(chip.id)) {
                    graphics.drawCenteredString(font, chip.label, chip.x + chip.w / 2, chip.y + 4, 0xFFE8E8E8);
                    continue;
                }
                int bg = chip.active ? 0xFF3C8527
                        : !chip.enabled ? 0xFF222222
                        : hover ? 0xFF424242
                        : 0xFF2D2D2D;
                int border = chip.active ? 0xFF56A83B : hover ? 0xFF6B6B6B : 0xFF3A3A3A;
                int textColor = chip.enabled || chip.active ? 0xFFFFFFFF : 0xFF666666;
                graphics.fill(chip.x, chip.y, chip.x + chip.w, chip.y + chip.h, bg);
                graphics.renderOutline(chip.x, chip.y, chip.w, chip.h, border);
                graphics.drawCenteredString(font, chip.label, chip.x + chip.w / 2, chip.y + 4, textColor);
            }
            graphics.pose().popPose();
            return;
        }

        if (toastText != null) {
            long left = toastUntilNanos - Util.getNanos();
            if (left <= 0L) {
                toastText = null;
                return;
            }
            float alpha = left < 350_000_000L ? left / 350_000_000.0F : 1.0F;
            int aBg = Math.round(0xB8 * alpha) << 24;
            int aText = Math.max(8, Math.round(0xFF * alpha)) << 24;
            int w = font.width(toastText) + 14;
            int x = (screenWidth - w) / 2;
            int y = BAR_Y;

            graphics.pose().pushPose();
            graphics.pose().translate(0.0F, 0.0F, 420.0F);
            graphics.fill(x, y, x + w, y + 18, aBg | 0x141414);
            graphics.drawCenteredString(font, toastText, screenWidth / 2, y + 5, aText | 0xFFFFFF);
            graphics.pose().popPose();
        }
    }

    private static void clickSound() {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }
}
