package com.forgecore.diegesisplus;

import com.mojang.blaze3d.systems.RenderSystem;
import com.pockyl.diegesis.impl.StationRegistry;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class DiegesisPlusScreen extends Screen {
    private static final int CONTENT_WIDTH = 300;
    private static final int HEADER_HEIGHT = 124;
    private static final int FOOTER_HEIGHT = 34;
    private static final int ROW_HEIGHT = 26;

    private final Screen parent;
    private final List<BlockItemEntry> allBlocks = new ArrayList<>();
    private final List<BlockItemEntry> stationBlocks = new ArrayList<>();
    private final Map<ResourceLocation, Float> rowOffsets = new HashMap<>();

    private boolean stationsOnly = true;
    private String searchQuery = "";
    private BlockList blockList;
    private ResourceLocation lastToggledId;
    private long lastFrameNanos = Util.getNanos();

    public DiegesisPlusScreen(Screen parent) {
        super(Component.literal("Diegesis+"));
        this.parent = parent;
        loadBlocks();
    }

    private void loadBlocks() {
        for (Block block : BuiltInRegistries.BLOCK) {
            if (block == Blocks.AIR) {
                continue;
            }
            ItemStack icon = new ItemStack(block);
            if (icon.isEmpty()) {
                continue;
            }
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
            String name = block.getName().getString();
            BlockItemEntry entry = new BlockItemEntry(id, name, icon);
            allBlocks.add(entry);
            if (isStationBlock(block) || DiegesisPlusConfig.isBlockVanilla(id)) {
                stationBlocks.add(entry);
            }
        }
        Comparator<BlockItemEntry> byName = Comparator.comparing(e -> e.name.toLowerCase(Locale.ROOT));
        allBlocks.sort(byName);
        stationBlocks.sort(byName);
        if (stationBlocks.isEmpty()) {
            stationsOnly = false;
        }
    }

    private static boolean isStationBlock(Block block) {
        try {
            return StationRegistry.find(block.defaultBlockState()).isPresent();
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    private static int vanillaRank(ResourceLocation id) {
        List<? extends String> list = DiegesisPlusConfig.VANILLA_BLOCKS.get();
        String fullId = id.toString();
        String ns = id.getNamespace();
        for (int i = list.size() - 1; i >= 0; i--) {
            String trimmed = list.get(i).trim();
            if (trimmed.equals(fullId) || trimmed.equals(ns)) {
                return i;
            }
        }
        return -1;
    }

    @Override
    protected void init() {
        int left = (this.width - CONTENT_WIDTH) / 2;
        lastFrameNanos = Util.getNanos();

        addRenderableWidget(new GlobalSwitchButton(left, 24, CONTENT_WIDTH, 20));

        if (CameraOffsetHelper.hasRecipeViewer()) {
            addRenderableWidget(Button.builder(recipeModeLabel(), button -> {
                DiegesisPlusConfig.cycleRecipeMode();
                button.setMessage(recipeModeLabel());
            }).bounds(left, 48, 148, 20).build());
        } else {
            addRenderableWidget(new BookSwitchButton(left, 48, 148, 20));
        }

        addRenderableWidget(Button.builder(Component.translatable("screen.diegesisplus.camera_button"), button ->
                Minecraft.getInstance().setScreen(new CameraSettingsScreen(this))
        ).bounds(left + 152, 48, 148, 20).build());

        addRenderableWidget(Button.builder(buttonPositionLabel(), button -> {
            DiegesisPlusConfig.cycleButtonPosition();
            button.setMessage(buttonPositionLabel());
        }).bounds(left, 72, CONTENT_WIDTH, 20).build());

        int filterW = 72;
        EditBox searchBox = new EditBox(this.font, left, 98, CONTENT_WIDTH - filterW - 4, 20, Component.translatable("screen.diegesisplus.search"));
        searchBox.setMaxLength(128);
        searchBox.setHint(Component.translatable("screen.diegesisplus.search_hint"));
        searchBox.setValue(searchQuery);
        searchBox.setResponder(value -> {
            searchQuery = value;
            rebuildList(true);
        });
        addRenderableWidget(searchBox);

        addRenderableWidget(Button.builder(filterLabel(), button -> {
            stationsOnly = !stationsOnly;
            button.setMessage(filterLabel());
            rebuildList(true);
        }).bounds(left + CONTENT_WIDTH - filterW, 98, filterW, 20).build());

        int listHeight = Math.max(48, this.height - HEADER_HEIGHT - FOOTER_HEIGHT);
        blockList = new BlockList(this.minecraft, this.width, listHeight, HEADER_HEIGHT, ROW_HEIGHT);
        addRenderableWidget(blockList);
        rebuildList(true);

        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> onClose())
                .bounds((this.width - 150) / 2, this.height - 27, 150, 20)
                .build());
    }

    private Component recipeModeLabel() {
        String viewer = CameraOffsetHelper.viewerName();
        return switch (DiegesisPlusConfig.effectiveRecipeMode()) {
            case BOOK -> Component.translatable("screen.diegesisplus.recipe_mode.book");
            case JEI -> Component.translatable("screen.diegesisplus.recipe_mode.viewer", viewer);
            default -> Component.translatable("screen.diegesisplus.recipe_mode.both", viewer);
        };
    }

    private Component buttonPositionLabel() {
        String key = switch (DiegesisPlusConfig.BUTTON_POSITION.get()) {
            case INVENTORY -> "screen.diegesisplus.button_pos.inventory";
            case PAUSE_MENU -> "screen.diegesisplus.button_pos.pause_menu";
            case HIDDEN -> "screen.diegesisplus.button_pos.hidden";
        };
        return Component.translatable("screen.diegesisplus.button_pos", Component.translatable(key));
    }

    private Component filterLabel() {
        return Component.translatable(stationsOnly ? "screen.diegesisplus.filter_stations" : "screen.diegesisplus.filter_all");
    }

    private void rebuildList(boolean resetScroll) {
        if (blockList == null) {
            return;
        }
        String query = searchQuery.trim().toLowerCase(Locale.ROOT);
        List<BlockItemEntry> source = stationsOnly ? stationBlocks : allBlocks;
        List<BlockItemEntry> matched = new ArrayList<>();
        for (BlockItemEntry item : source) {
            if (query.isEmpty()
                    || item.name.toLowerCase(Locale.ROOT).contains(query)
                    || item.id.toString().toLowerCase(Locale.ROOT).contains(query)) {
                matched.add(item);
            }
        }
        matched.sort(Comparator.comparingInt((BlockItemEntry e) -> -vanillaRank(e.id))
                .thenComparing(e -> e.name.toLowerCase(Locale.ROOT)));
        if (resetScroll) {
            rowOffsets.clear();
        }
        blockList.replaceEntries(matched, resetScroll);
    }

    private void onBlockToggled(ResourceLocation toggledId) {
        if (blockList == null) {
            return;
        }
        Map<ResourceLocation, Float> prevY = new HashMap<>();
        List<BlockList.Row> oldRows = blockList.children();
        for (int i = 0; i < oldRows.size(); i++) {
            ResourceLocation id = oldRows.get(i).item.id;
            prevY.put(id, i * ROW_HEIGHT + rowOffsets.getOrDefault(id, 0.0F));
        }
        double currentScroll = blockList.getScrollAmount();

        rebuildList(false);

        List<BlockList.Row> newRows = blockList.children();
        for (int i = 0; i < newRows.size(); i++) {
            ResourceLocation id = newRows.get(i).item.id;
            Float oldPos = prevY.get(id);
            if (oldPos != null) {
                float delta = oldPos - (i * ROW_HEIGHT);
                if (Math.abs(delta) > 0.5F) {
                    rowOffsets.put(id, delta);
                } else {
                    rowOffsets.remove(id);
                }
            }
        }
        blockList.setScrollAmount(currentScroll);
        lastToggledId = toggledId;
    }

    private void tickAnimations() {
        long now = Util.getNanos();
        double dt = Math.min((now - lastFrameNanos) / 1.0e9, 0.05);
        lastFrameNanos = now;

        if (!rowOffsets.isEmpty()) {
            float decay = (float) Math.exp(-dt * 14.0);
            var it = rowOffsets.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<ResourceLocation, Float> entry = it.next();
                float next = entry.getValue() * decay;
                if (Math.abs(next) < 0.25F) {
                    it.remove();
                } else {
                    entry.setValue(next);
                }
            }
        }
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        tickAnimations();
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        guiGraphics.drawCenteredString(this.font, this.title, this.width / 2, 9, 0xFFFFFF);
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(parent);
    }

    static void drawBedrockSwitch(GuiGraphics graphics, int x, int y, boolean on, boolean dimmed) {
        int track = dimmed ? 0xFF3A3A3A : (on ? 0xFF3C8527 : 0xFF5A5A5A);
        int trackTop = dimmed ? 0xFF2B2B2B : (on ? 0xFF2A641C : 0xFF424242);
        int knob = dimmed ? 0xFF8C8C8C : 0xFFE8E8E8;
        int knobLight = dimmed ? 0xFFA3A3A3 : 0xFFFFFFFF;
        int knobShadow = dimmed ? 0xFF636363 : 0xFF9B9B9B;

        graphics.fill(x, y, x + 26, y + 12, 0xFF1E1E1E);
        graphics.fill(x + 1, y + 1, x + 25, y + 11, track);
        graphics.fill(x + 1, y + 1, x + 25, y + 2, trackTop);

        int kx = on ? x + 15 : x + 1;
        graphics.fill(kx, y + 1, kx + 10, y + 11, knob);
        graphics.fill(kx, y + 1, kx + 10, y + 2, knobLight);
        graphics.fill(kx, y + 10, kx + 10, y + 11, knobShadow);
    }

    private record BlockItemEntry(ResourceLocation id, String name, ItemStack icon) {
    }

    private final class GlobalSwitchButton extends AbstractWidget {
        private GlobalSwitchButton(int x, int y, int width, int height) {
            super(x, y, width, height, Component.translatable("screen.diegesisplus.global_3d"));
        }

        @Override
        protected void renderWidget(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
            RenderSystem.enableBlend();
            guiGraphics.blitSprite(InventoryToggleUi.VANILLA_BUTTON.get(this.active, this.isHoveredOrFocused()), getX(), getY(), width, height);
            guiGraphics.drawString(font, getMessage(), getX() + 8, getY() + 6, 0xFFFFFF);

            boolean is3d = !DiegesisPlusConfig.VANILLA_MODE.get();
            drawBedrockSwitch(guiGraphics, getX() + width - 34, getY() + 4, is3d, false);
        }

        @Override
        public void onClick(double mouseX, double mouseY) {
            DiegesisPlus.toggleGlobalMode(false);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput narrationElementOutput) {
            defaultButtonNarrationText(narrationElementOutput);
        }
    }

    private final class BookSwitchButton extends AbstractWidget {
        private BookSwitchButton(int x, int y, int width, int height) {
            super(x, y, width, height, Component.translatable("screen.diegesisplus.book_toggle"));
        }

        @Override
        protected void renderWidget(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
            RenderSystem.enableBlend();
            guiGraphics.blitSprite(InventoryToggleUi.VANILLA_BUTTON.get(this.active, this.isHoveredOrFocused()), getX(), getY(), width, height);
            guiGraphics.drawString(font, getMessage(), getX() + 8, getY() + 6, 0xFFFFFF);
            drawBedrockSwitch(guiGraphics, getX() + width - 34, getY() + 4, DiegesisPlusConfig.shouldShowRecipeBook(), false);
        }

        @Override
        public void onClick(double mouseX, double mouseY) {
            DiegesisPlusConfig.cycleRecipeMode();
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput narrationElementOutput) {
            defaultButtonNarrationText(narrationElementOutput);
        }
    }

    private final class BlockList extends ObjectSelectionList<BlockList.Row> {
        private BlockList(Minecraft minecraft, int width, int height, int y, int itemHeight) {
            super(minecraft, width, height, y, itemHeight);
        }

        void replaceEntries(List<BlockItemEntry> items, boolean resetScroll) {
            clearEntries();
            for (BlockItemEntry item : items) {
                addEntry(new Row(item));
            }
            if (resetScroll) {
                setScrollAmount(0);
            }
        }

        @Override
        public int getRowWidth() {
            return CONTENT_WIDTH;
        }

        @Override
        protected int getScrollbarPosition() {
            return this.width / 2 + CONTENT_WIDTH / 2 + 6;
        }

        @Override
        protected boolean isSelectedItem(int index) {
            return false;
        }

        final class Row extends ObjectSelectionList.Entry<Row> {
            private final BlockItemEntry item;

            private Row(BlockItemEntry item) {
                this.item = item;
            }

            @Override
            public void render(GuiGraphics guiGraphics, int index, int top, int left, int width, int height,
                               int mouseX, int mouseY, boolean hovering, float partialTick) {
                float animY = rowOffsets.getOrDefault(item.id, 0.0F);
                boolean glidingTop = item.id.equals(lastToggledId) && Math.abs(animY) > 0.5F;

                guiGraphics.pose().pushPose();
                guiGraphics.pose().translate(0.0F, animY, glidingTop ? 50.0F : 0.0F);

                if (hovering && Math.abs(animY) < 1.0F) {
                    guiGraphics.fill(left, top, left + width, top + height - 2, 0x28FFFFFF);
                }

                int sx = left + 3;
                int sy = top + 3;
                guiGraphics.fill(sx, sy, sx + 18, sy + 18, 0xFF373737);
                guiGraphics.fill(sx + 1, sy + 1, sx + 18, sy + 18, 0xFF8B8B8B);
                guiGraphics.fill(sx + 1, sy + 1, sx + 17, sy + 17, 0xFF555555);
                guiGraphics.renderFakeItem(item.icon, sx + 1, sy + 1);

                int textMaxW = width - 64;
                String title = font.plainSubstrByWidth(item.name, textMaxW);
                String idText = font.plainSubstrByWidth(item.id.toString(), textMaxW);
                guiGraphics.drawString(font, title, left + 26, top + 3, 0xFFFFFF);
                guiGraphics.drawString(font, idText, left + 26, top + 13, 0xFFA0A0A0);

                boolean block3d = !DiegesisPlusConfig.isBlockVanilla(item.id);
                drawBedrockSwitch(guiGraphics, left + width - 30, top + 6, block3d, DiegesisPlusConfig.VANILLA_MODE.get());

                guiGraphics.pose().popPose();
            }

            @Override
            public boolean mouseClicked(double mouseX, double mouseY, int button) {
                if (button == 0) {
                    DiegesisPlusConfig.toggleBlock(item.id);
                    minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                    minecraft.tell(() -> onBlockToggled(item.id));
                    return true;
                }
                return false;
            }

            @Override
            public Component getNarration() {
                return Component.literal(item.name);
            }
        }
    }
}
