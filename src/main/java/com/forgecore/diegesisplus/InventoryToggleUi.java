package com.forgecore.diegesisplus;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.WidgetSprites;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.ScreenEvent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class InventoryToggleUi {
    static final WidgetSprites VANILLA_BUTTON = new WidgetSprites(
            ResourceLocation.withDefaultNamespace("widget/button"),
            ResourceLocation.withDefaultNamespace("widget/button_disabled"),
            ResourceLocation.withDefaultNamespace("widget/button_highlighted")
    );
    private static final ResourceLocation SETTINGS_ICON = ResourceLocation.fromNamespaceAndPath(
            DiegesisPlus.MOD_ID, "textures/gui/settings_icon.png"
    );

    public void onScreenInit(ScreenEvent.Init.Post event) {
        DiegesisPlusConfig.ButtonPosition pos = DiegesisPlusConfig.BUTTON_POSITION.get();
        if (pos == DiegesisPlusConfig.ButtonPosition.HIDDEN) {
            return;
        }
        Screen screen = event.getScreen();
        if (pos == DiegesisPlusConfig.ButtonPosition.PAUSE_MENU) {
            if (screen instanceof PauseScreen) {
                event.addListener(new MiniMenuButton(screen, true));
            }
            return;
        }
        if (screen instanceof InventoryScreen || screen instanceof CreativeModeInventoryScreen) {
            event.addListener(new MiniMenuButton(screen, false));
        }
    }

    private static final class MiniMenuButton extends AbstractWidget {
        private static final int SIZE = 20;
        private static final int CREATIVE_TAB_H = 28;
        private final Screen parent;
        private final boolean pauseMenu;
        private final boolean creative;

        private MiniMenuButton(Screen parent, boolean pauseMenu) {
            super(0, 0, SIZE, SIZE, Component.literal("Diegesis+"));
            this.parent = parent;
            this.pauseMenu = pauseMenu;
            this.creative = parent instanceof CreativeModeInventoryScreen;
            setTooltip(Tooltip.create(Component.translatable("tooltip.diegesisplus.menu_button")));
            updatePosition();
        }

        private void updatePosition() {
            if (pauseMenu) {
                updatePausePosition();
            } else {
                updateInventoryPosition((AbstractContainerScreen<?>) parent);
            }
        }

        private void updatePausePosition() {
            int leftEdge = parent.width / 2 - 102;
            AbstractWidget anchor = null;
            List<AbstractWidget> leftColumn = new ArrayList<>();

            for (GuiEventListener child : parent.children()) {
                if (child instanceof AbstractWidget other && other != this && other.visible
                        && other.getHeight() == SIZE && Math.abs(other.getX() - leftEdge) <= 4) {
                    leftColumn.add(other);
                    if (hasTranslationKey(other, "menu.options")) {
                        anchor = other;
                    } else if (anchor == null && hasTranslationKey(other, "menu.returnToGame")) {
                        anchor = other;
                    }
                }
            }

            int anchorX = anchor != null ? anchor.getX() : leftEdge;
            int anchorY = anchor != null ? anchor.getY() : parent.height / 4 + 96 - 16;

            // Ставим слева от Options как в Create, при наложении смещаемся на ближайшую свободную строку в том же столбце
            List<int[]> candidates = new ArrayList<>();
            candidates.add(new int[] {anchorX - SIZE - 4, anchorY});

            leftColumn.sort(Comparator.comparingInt(w -> Math.abs(w.getY() - anchorY)));
            for (AbstractWidget row : leftColumn) {
                if (row != anchor) {
                    candidates.add(new int[] {row.getX() - SIZE - 4, row.getY()});
                }
            }
            candidates.add(new int[] {anchorX - (SIZE + 4) * 2, anchorY});

            for (int[] pos : candidates) {
                if (fitsScreen(pos[0], pos[1]) && !overlapsAnyWidget(pos[0], pos[1])) {
                    setPosition(pos[0], pos[1]);
                    return;
                }
            }
            setPosition(candidates.get(0)[0], candidates.get(0)[1]);
        }

        private static boolean hasTranslationKey(AbstractWidget widget, String key) {
            return widget.getMessage().getContents() instanceof TranslatableContents t && key.equals(t.getKey());
        }

        private void updateInventoryPosition(AbstractContainerScreen<?> container) {
            int left = container.getGuiLeft();
            int top = container.getGuiTop();
            int w = container.getXSize();
            int h = container.getYSize();

            int[][] candidates;
            if (creative) {
                AbstractWidget nextBtn = findCreativeNextButton(left, top, w);
                if (nextBtn != null) {
                    candidates = new int[][] {
                            {nextBtn.getX() - SIZE - 3, nextBtn.getY()},
                            {left + w + 3, top},
                            {left + w + 3, top + h - SIZE}
                    };
                } else {
                    candidates = new int[][] {
                            {left + w + 3, top},
                            {left + w + 3, top + h - SIZE},
                            {left - SIZE - 3, top + h - SIZE}
                    };
                }
            } else {
                candidates = new int[][] {
                        {left + w - SIZE, top - SIZE - 2},
                        {left + w - SIZE * 2 - 2, top - SIZE - 2},
                        {left + w - SIZE * 3 - 4, top - SIZE - 2},
                        {left, top - SIZE - 2},
                        {left + w - SIZE, top + h + 2}
                };
            }

            for (int[] pos : candidates) {
                if (fitsScreen(pos[0], pos[1]) && !overlapsAnyWidget(pos[0], pos[1])) {
                    setPosition(pos[0], pos[1]);
                    return;
                }
            }
            setPosition(candidates[0][0], candidates[0][1]);
        }

        private AbstractWidget findCreativeNextButton(int left, int top, int w) {
            for (GuiEventListener child : parent.children()) {
                if (child instanceof AbstractWidget other && other != this && other.visible
                        && other.getY() < top - CREATIVE_TAB_H
                        && other.getX() >= left + w / 2) {
                    return other;
                }
            }
            return null;
        }

        private boolean fitsScreen(int x, int y) {
            return x >= 2 && y >= 2 && x + SIZE <= parent.width - 2 && y + SIZE <= parent.height - 2;
        }

        private boolean overlapsAnyWidget(int x, int y) {
            for (GuiEventListener child : parent.children()) {
                if (child instanceof AbstractWidget other && other != this && other.visible) {
                    if (x < other.getX() + other.getWidth() && x + SIZE > other.getX()
                            && y < other.getY() + other.getHeight() && y + SIZE > other.getY()) {
                        return true;
                    }
                }
            }
            return false;
        }

        @Override
        protected void renderWidget(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
            DiegesisPlusConfig.ButtonPosition pos = DiegesisPlusConfig.BUTTON_POSITION.get();
            boolean shouldShow = pauseMenu
                    ? pos == DiegesisPlusConfig.ButtonPosition.PAUSE_MENU
                    : pos == DiegesisPlusConfig.ButtonPosition.INVENTORY;
            if (!shouldShow) {
                return;
            }
            updatePosition();

            RenderSystem.enableBlend();
            guiGraphics.blitSprite(VANILLA_BUTTON.get(this.active, this.isHoveredOrFocused()), getX(), getY(), width, height);

            boolean is3d = !DiegesisPlusConfig.VANILLA_MODE.get();
            if (!is3d) {
                RenderSystem.setShaderColor(0.55F, 0.55F, 0.55F, 1.0F);
            }
            guiGraphics.blit(SETTINGS_ICON, getX() + 2, getY() + 2, 0.0F, 0.0F, 16, 16, 16, 16);
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            if (!this.active || !this.visible || !isMouseOver(mouseX, mouseY)) {
                return false;
            }
            if (button == 0) {
                playDownSound(Minecraft.getInstance().getSoundManager());
                Minecraft.getInstance().setScreen(new DiegesisPlusScreen(parent));
                return true;
            }
            if (button == 1) {
                playDownSound(Minecraft.getInstance().getSoundManager());
                DiegesisPlus.toggleGlobalMode(true);
                return true;
            }
            return false;
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput narrationElementOutput) {
            defaultButtonNarrationText(narrationElementOutput);
        }
    }
}
