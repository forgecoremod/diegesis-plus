package com.forgecore.diegesisplus;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyModifier;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

@Mod(value = DiegesisPlus.MOD_ID, dist = Dist.CLIENT)
public final class DiegesisPlus {
    public static final String MOD_ID = "diegesisplus";

    public static final KeyMapping TOGGLE_MODE_KEY = new KeyMapping(
            "key.diegesisplus.toggle_mode",
            KeyConflictContext.IN_GAME,
            KeyModifier.NONE,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_K,
            "key.categories.diegesisplus"
    );

    public static final KeyMapping TOGGLE_BLOCK_KEY = new KeyMapping(
            "key.diegesisplus.toggle_block",
            KeyConflictContext.IN_GAME,
            KeyModifier.SHIFT,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_K,
            "key.categories.diegesisplus"
    );

    public static final KeyMapping CAMERA_EDIT_KEY = new KeyMapping(
            "key.diegesisplus.camera_edit",
            KeyConflictContext.UNIVERSAL,
            KeyModifier.ALT,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_K,
            "key.categories.diegesisplus"
    );

    public static final KeyMapping ONE_TIME_OVERRIDE_KEY = new KeyMapping(
            "key.diegesisplus.one_time_override",
            KeyConflictContext.IN_GAME,
            KeyModifier.NONE,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_LEFT_ALT,
            "key.categories.diegesisplus"
    );

    public static final KeyMapping OPEN_SETTINGS_KEY = new KeyMapping(
            "key.diegesisplus.open_settings",
            KeyConflictContext.IN_GAME,
            KeyModifier.NONE,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_UNKNOWN,
            "key.categories.diegesisplus"
    );

    public DiegesisPlus(IEventBus modEventBus, ModContainer modContainer) {
        modContainer.registerConfig(ModConfig.Type.CLIENT, DiegesisPlusConfig.SPEC);
        modContainer.registerExtensionPoint(IConfigScreenFactory.class, (container, parent) -> new DiegesisPlusScreen(parent));

        InventoryToggleUi inventoryUi = new InventoryToggleUi();

        modEventBus.addListener(this::onRegisterKeys);
        NeoForge.EVENT_BUS.addListener(this::onClientTick);
        NeoForge.EVENT_BUS.addListener(inventoryUi::onScreenInit);
    }

    public static boolean matchesCameraEditKey(int keyCode, int scanCode) {
        if (CAMERA_EDIT_KEY.isUnbound()) {
            return false;
        }
        return CAMERA_EDIT_KEY.matches(keyCode, scanCode)
                && CAMERA_EDIT_KEY.getKeyModifier().isActive(KeyConflictContext.UNIVERSAL);
    }

    public static boolean isOneTimeOverrideHeld() {
        if (ONE_TIME_OVERRIDE_KEY.isUnbound()) {
            return false;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.getWindow() == null) {
            return false;
        }
        InputConstants.Key key = ONE_TIME_OVERRIDE_KEY.getKey();
        long window = mc.getWindow().getWindow();
        if (key.getType() == InputConstants.Type.KEYSYM) {
            return InputConstants.isKeyDown(window, key.getValue());
        }
        if (key.getType() == InputConstants.Type.MOUSE) {
            return GLFW.glfwGetMouseButton(window, key.getValue()) == GLFW.GLFW_PRESS;
        }
        return ONE_TIME_OVERRIDE_KEY.isDown();
    }

    public static boolean toggleGlobalMode(boolean notify) {
        boolean vanilla = !DiegesisPlusConfig.VANILLA_MODE.get();
        DiegesisPlusConfig.VANILLA_MODE.set(vanilla);
        DiegesisPlusConfig.SPEC.save();

        Minecraft mc = Minecraft.getInstance();
        if (notify && mc.player != null) {
            mc.player.displayClientMessage(
                    Component.translatable(vanilla ? "message.diegesisplus.mode_vanilla" : "message.diegesisplus.mode_3d"),
                    true
            );
        }
        return vanilla;
    }

    private static void toggleLookedAtBlock(Minecraft mc) {
        if (mc.level != null && mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
            BlockState state = mc.level.getBlockState(hit.getBlockPos());
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
            boolean vanilla = DiegesisPlusConfig.toggleBlock(id);
            mc.player.displayClientMessage(
                    Component.translatable(
                            vanilla ? "message.diegesisplus.block_vanilla" : "message.diegesisplus.block_3d",
                            state.getBlock().getName()
                    ),
                    true
            );
        } else {
            mc.player.displayClientMessage(Component.translatable("message.diegesisplus.no_block"), true);
        }
    }

    private void onRegisterKeys(RegisterKeyMappingsEvent event) {
        event.register(TOGGLE_MODE_KEY);
        event.register(TOGGLE_BLOCK_KEY);
        event.register(CAMERA_EDIT_KEY);
        event.register(ONE_TIME_OVERRIDE_KEY);
        event.register(OPEN_SETTINGS_KEY);
    }

    private void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }

        while (OPEN_SETTINGS_KEY.consumeClick()) {
            if (mc.screen == null) {
                mc.setScreen(new DiegesisPlusScreen(null));
            }
        }

        boolean blockToggled = false;
        while (TOGGLE_BLOCK_KEY.consumeClick()) {
            blockToggled = true;
            toggleLookedAtBlock(mc);
        }

        while (TOGGLE_MODE_KEY.consumeClick()) {
            if (!blockToggled && !Screen.hasAltDown()) {
                toggleGlobalMode(true);
            }
        }
    }
}
