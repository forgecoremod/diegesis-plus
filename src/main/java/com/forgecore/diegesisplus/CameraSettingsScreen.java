package com.forgecore.diegesisplus;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.function.BooleanSupplier;

public final class CameraSettingsScreen extends Screen {
    private static final int CONTENT_WIDTH = 280;
    private static final int HALF_WIDTH = 138;

    private final Screen parent;
    private Button presetButton;
    private Button transitionButton;
    private Button sideButton;
    private OffsetSlider offsetSlider;
    private int sectionDividerY;

    public CameraSettingsScreen(Screen parent) {
        super(Component.translatable("screen.diegesisplus.camera_title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int left = (this.width - CONTENT_WIDTH) / 2;
        int right = left + HALF_WIDTH + 4;
        DiegesisPlusConfig.RecipeMode mode = DiegesisPlusConfig.effectiveRecipeMode();
        boolean hasBook = mode.showsBook();

        presetButton = null;
        sideButton = null;
        offsetSlider = null;

        int y = 24;
        if (CameraOffsetHelper.hasRecipeViewer()) {
            addRenderableWidget(Button.builder(recipeModeLabel(), b -> {
                DiegesisPlusConfig.cycleRecipeMode();
                rebuildWidgets();
            }).bounds(left, y, HALF_WIDTH, 20).build());
        } else {
            addRenderableWidget(new ToggleRowButton(
                    left, y, HALF_WIDTH, 20,
                    Component.translatable("screen.diegesisplus.book_toggle"),
                    DiegesisPlusConfig::shouldShowRecipeBook,
                    () -> {
                        DiegesisPlusConfig.cycleRecipeMode();
                        rebuildWidgets();
                    }
            ));
        }

        if (hasBook) {
            presetButton = addRenderableWidget(Button.builder(presetLabel(), b -> {
                DiegesisPlusConfig.cycleCameraPreset();
                refreshLabels();
            }).bounds(right, y, HALF_WIDTH, 20).build());
            y += 22;

            transitionButton = addRenderableWidget(Button.builder(transitionLabel(), b -> {
                DiegesisPlusConfig.cycleTransitionMode();
                refreshLabels();
            }).bounds(left, y, CONTENT_WIDTH, 20).build());
            y += 24;
        } else {
            transitionButton = addRenderableWidget(Button.builder(transitionLabel(), b -> {
                DiegesisPlusConfig.cycleTransitionMode();
                refreshLabels();
            }).bounds(right, y, HALF_WIDTH, 20).build());
            y += 24;
        }

        sectionDividerY = y;
        y += 16;

        if (mode == DiegesisPlusConfig.RecipeMode.BOOK) {
            sideButton = addRenderableWidget(Button.builder(sideLabel(), b -> {
                DiegesisPlusConfig.toggleBookSide();
                refreshLabels();
            }).bounds(left, y, HALF_WIDTH, 20).build());

            offsetSlider = addRenderableWidget(new OffsetSlider(right, y, HALF_WIDTH, 20));
            y += 22;
            addBookControls(left, y);
        } else if (mode == DiegesisPlusConfig.RecipeMode.JEI) {
            offsetSlider = addRenderableWidget(new OffsetSlider(left, y, CONTENT_WIDTH, 20));
        } else if (mode == DiegesisPlusConfig.RecipeMode.BOTH) {
            addBookControls(left, y);
        }

        int footerY = this.height - 26;
        addRenderableWidget(Button.builder(Component.translatable("screen.diegesisplus.reset"), b -> {
            DiegesisPlusConfig.resetCameraSettings();
            refreshLabels();
        }).bounds(left, footerY, HALF_WIDTH, 20).build());

        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
                .bounds(right, footerY, HALF_WIDTH, 20).build());

        refreshLabels();
    }

    private void addBookControls(int left, int startY) {
        int y = startY;
        addRenderableWidget(new ToggleRowButton(
                left, y, CONTENT_WIDTH, 20,
                Component.translatable("screen.diegesisplus.pinned_recipes"),
                DiegesisPlusConfig.PINNED_RECIPES::get,
                DiegesisPlusConfig::togglePinnedRecipes
        ));
        y += 22;

        addRenderableWidget(new ToggleRowButton(
                left, y, CONTENT_WIDTH, 20,
                Component.translatable("screen.diegesisplus.book_motion"),
                DiegesisPlusConfig.BOOK_MOTION::get,
                () -> {
                    DiegesisPlusConfig.toggleBookMotion();
                    refreshLabels();
                }
        ));
        y += 22;

        addRenderableWidget(new ToggleRowButton(
                left, y, CONTENT_WIDTH, 20,
                Component.translatable("screen.diegesisplus.book_instant_open"),
                DiegesisPlusConfig.BOOK_INSTANT_OPEN::get,
                () -> {
                    DiegesisPlusConfig.toggleBookInstantOpen();
                    refreshLabels();
                }
        ));
        y += 22;

        addRenderableWidget(new ToggleRowButton(
                left, y, CONTENT_WIDTH, 20,
                Component.translatable("screen.diegesisplus.book_smooth_scroll"),
                DiegesisPlusConfig.SMOOTH_BOOK_SCROLL::get,
                DiegesisPlusConfig::toggleSmoothBookScroll
        ));
    }

    private void refreshLabels() {
        if (presetButton != null) {
            presetButton.setMessage(presetLabel());
        }
        if (transitionButton != null) {
            transitionButton.setMessage(transitionLabel());
        }
        if (sideButton != null) {
            sideButton.setMessage(sideLabel());
        }
        if (offsetSlider != null) {
            offsetSlider.syncFromConfig();
        }
    }

    private Component recipeModeLabel() {
        String viewer = CameraOffsetHelper.viewerName();
        return switch (DiegesisPlusConfig.effectiveRecipeMode()) {
            case BOOK -> Component.translatable("screen.diegesisplus.recipe_mode.book");
            case JEI -> Component.translatable("screen.diegesisplus.recipe_mode.viewer", viewer);
            default -> Component.translatable("screen.diegesisplus.recipe_mode.both", viewer);
        };
    }

    private Component presetLabel() {
        String key = switch (DiegesisPlusConfig.CAMERA_PRESET.get()) {
            case DEFAULT -> "screen.diegesisplus.preset.default";
            case SNAPPY -> "screen.diegesisplus.preset.snappy";
            case STATIC -> "screen.diegesisplus.preset.static";
            case INSTANT -> "screen.diegesisplus.preset.instant";
            case CUSTOM -> "screen.diegesisplus.preset.custom";
        };
        return Component.translatable("screen.diegesisplus.preset", Component.translatable(key));
    }

    private Component sideLabel() {
        String key = DiegesisPlusConfig.BOOK_SIDE.get() == DiegesisPlusConfig.Side.LEFT
                ? "screen.diegesisplus.camera_side.left"
                : "screen.diegesisplus.camera_side.right";
        return Component.translatable("screen.diegesisplus.camera_side_short", Component.translatable(key));
    }

    private Component transitionLabel() {
        String key = switch (DiegesisPlusConfig.TRANSITION_MODE.get()) {
            case NORMAL -> "screen.diegesisplus.transition.normal";
            case FAST -> "screen.diegesisplus.transition.fast";
            case INSTANT -> "screen.diegesisplus.transition.instant";
        };
        return Component.translatable("screen.diegesisplus.transition_short", Component.translatable(key));
    }

    private Component modeSectionTitle() {
        String viewer = CameraOffsetHelper.viewerName();
        return switch (DiegesisPlusConfig.effectiveRecipeMode()) {
            case BOOK -> Component.translatable("screen.diegesisplus.section.book");
            case JEI -> Component.translatable("screen.diegesisplus.section.viewer", viewer);
            case BOTH -> Component.translatable("screen.diegesisplus.section.both", viewer);
            case NONE -> Component.empty();
        };
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        int left = (this.width - CONTENT_WIDTH) / 2;
        graphics.drawCenteredString(this.font, this.title, this.width / 2, 10, 0xFFFFFF);

        Component section = modeSectionTitle();
        if (!section.getString().isEmpty()) {
            graphics.fill(left, sectionDividerY, left + CONTENT_WIDTH, sectionDividerY + 1, 0x40FFFFFF);
            graphics.drawString(this.font, section, left, sectionDividerY + 4, 0xFFB8B8B8);
        }

        DiegesisPlusConfig.RecipeMode mode = DiegesisPlusConfig.effectiveRecipeMode();
        Component hint = switch (mode) {
            case BOOK -> Component.translatable("screen.diegesisplus.live_hint");
            case JEI -> Component.translatable("screen.diegesisplus.live_hint_jei");
            case BOTH -> Component.translatable("screen.diegesisplus.live_hint_book_only");
            case NONE -> Component.empty();
        };
        if (!hint.getString().isEmpty()) {
            graphics.drawCenteredString(this.font, hint, this.width / 2, this.height - 38, 0xFFA0A0A0);
        }
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(parent);
    }

    private static final class OffsetSlider extends AbstractSliderButton {
        private OffsetSlider(int x, int y, int width, int height) {
            super(x, y, width, height, Component.empty(), DiegesisPlusConfig.CAMERA_OFFSET.get() / 25.0);
            updateMessage();
        }

        void syncFromConfig() {
            this.value = DiegesisPlusConfig.CAMERA_OFFSET.get() / 25.0;
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            int percent = (int) Math.round(this.value * 25.0);
            setMessage(Component.translatable("screen.diegesisplus.camera_offset_short", percent));
        }

        @Override
        protected void applyValue() {
            DiegesisPlusConfig.setCameraOffset((int) Math.round(this.value * 25.0));
        }
    }

    private final class ToggleRowButton extends AbstractWidget {
        private final BooleanSupplier state;
        private final Runnable onToggle;

        private ToggleRowButton(int x, int y, int width, int height, Component label, BooleanSupplier state, Runnable onToggle) {
            super(x, y, width, height, label);
            this.state = state;
            this.onToggle = onToggle;
        }

        @Override
        protected void renderWidget(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
            RenderSystem.enableBlend();
            guiGraphics.blitSprite(InventoryToggleUi.VANILLA_BUTTON.get(this.active, this.isHoveredOrFocused()), getX(), getY(), width, height);
            guiGraphics.drawString(font, getMessage(), getX() + 8, getY() + 6, 0xFFFFFF);
            DiegesisPlusScreen.drawBedrockSwitch(guiGraphics, getX() + width - 34, getY() + 4, state.getAsBoolean(), false);
        }

        @Override
        public void onClick(double mouseX, double mouseY) {
            onToggle.run();
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput narrationElementOutput) {
            defaultButtonNarrationText(narrationElementOutput);
        }
    }
}
