package com.forgecore.diegesisplus;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.ArrayList;
import java.util.List;

public final class DiegesisPlusConfig {
    public enum RecipeMode {
        BOOK,
        JEI,
        BOTH,
        NONE;

        public boolean showsBook() {
            return this == BOOK || this == BOTH;
        }

        public boolean showsJei() {
            return this == JEI || this == BOTH;
        }
    }

    public enum ButtonPosition {
        INVENTORY,
        PAUSE_MENU,
        HIDDEN
    }

    public enum CameraPreset {
        DEFAULT,
        SNAPPY,
        STATIC,
        INSTANT,
        CUSTOM
    }

    public enum TransitionMode {
        NORMAL,
        FAST,
        INSTANT
    }

    public enum Side {
        LEFT,
        RIGHT;

        public Side opposite() {
            return this == LEFT ? RIGHT : LEFT;
        }
    }

    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.BooleanValue VANILLA_MODE;
    public static final ModConfigSpec.EnumValue<RecipeMode> RECIPE_MODE;
    public static final ModConfigSpec.BooleanValue PINNED_RECIPES;
    public static final ModConfigSpec.EnumValue<ButtonPosition> BUTTON_POSITION;
    public static final ModConfigSpec.EnumValue<CameraPreset> CAMERA_PRESET;
    public static final ModConfigSpec.EnumValue<Side> BOOK_SIDE;
    public static final ModConfigSpec.IntValue CAMERA_OFFSET;
    public static final ModConfigSpec.EnumValue<TransitionMode> TRANSITION_MODE;
    public static final ModConfigSpec.BooleanValue BOOK_MOTION;
    public static final ModConfigSpec.BooleanValue BOOK_INSTANT_OPEN;
    public static final ModConfigSpec.BooleanValue SMOOTH_BOOK_SCROLL;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> VANILLA_BLOCKS;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();

        VANILLA_MODE = builder
                .comment("Open stations using classic vanilla menus instead of 3D Diegesis mode")
                .define("vanillaMode", false);

        RECIPE_MODE = builder
                .comment("Which recipe viewer is shown at 3D stations: BOOK, JEI, BOTH, or NONE")
                .defineEnum("recipeMode", RecipeMode.BOTH);

        PINNED_RECIPES = builder
                .comment("Pin the clicked recipe on the right page and show a compact hover hint above the book")
                .define("pinnedRecipes", true);

        BUTTON_POSITION = builder
                .comment("Settings button placement: INVENTORY, PAUSE_MENU, or HIDDEN")
                .defineEnum("buttonPosition", ButtonPosition.INVENTORY);

        CAMERA_PRESET = builder
                .comment("Animation preset: DEFAULT, SNAPPY, STATIC, INSTANT, or CUSTOM")
                .defineEnum("cameraPreset", CameraPreset.DEFAULT);

        BOOK_SIDE = builder
                .comment("Station side in 3D Book mode: LEFT or RIGHT")
                .defineEnum("bookSide", Side.RIGHT);

        CAMERA_OFFSET = builder
                .comment("Horizontal framing offset as a percentage of screen width (0-25)")
                .defineInRange("cameraOffset", 13, 0, 25);

        TRANSITION_MODE = builder
                .comment("Camera transition animation speed: NORMAL, FAST, or INSTANT")
                .defineEnum("transitionMode", TransitionMode.NORMAL);

        BOOK_MOTION = builder
                .comment("Allow the 3D recipe book to gently bob and sway in the air")
                .define("bookMotion", true);

        BOOK_INSTANT_OPEN = builder
                .comment("Open the 3D recipe book immediately without unfolding animation")
                .define("bookInstantOpen", false);

        SMOOTH_BOOK_SCROLL = builder
                .comment("Turn strictly one page per scroll and ignore extra wheel ticks until the flip completes")
                .define("smoothBookScroll", false);

        VANILLA_BLOCKS = builder
                .comment("Block IDs (minecraft:crafting_table) or mod IDs (farmersdelight) that always use vanilla menus")
                .defineListAllowEmpty("vanillaBlocks", List.of(), () -> "", entry -> entry instanceof String s && !s.isBlank());

        SPEC = builder.build();
    }

    public static RecipeMode effectiveRecipeMode() {
        RecipeMode mode = RECIPE_MODE.get();
        if (!CameraOffsetHelper.hasRecipeViewer()) {
            return mode == RecipeMode.NONE ? RecipeMode.NONE : RecipeMode.BOOK;
        }
        return mode == RecipeMode.NONE ? RecipeMode.JEI : mode;
    }

    public static boolean shouldShowRecipeBook() {
        return effectiveRecipeMode().showsBook();
    }

    public static boolean shouldShowJei() {
        return CameraOffsetHelper.hasRecipeViewer() && effectiveRecipeMode().showsJei();
    }

    public static Side toggleBookSide() {
        Side next = BOOK_SIDE.get().opposite();
        BOOK_SIDE.set(next);
        SPEC.save();
        return next;
    }

    public static void setBookSide(Side side) {
        BOOK_SIDE.set(side);
        SPEC.save();
    }

    public static RecipeMode cycleRecipeMode() {
        RecipeMode current = effectiveRecipeMode();
        RecipeMode next;
        if (CameraOffsetHelper.hasRecipeViewer()) {
            next = switch (current) {
                case BOOK -> RecipeMode.JEI;
                case JEI -> RecipeMode.BOTH;
                default -> RecipeMode.BOOK;
            };
        } else {
            next = current == RecipeMode.NONE ? RecipeMode.BOOK : RecipeMode.NONE;
        }
        RECIPE_MODE.set(next);
        syncCameraPreset();
        SPEC.save();
        return next;
    }

    public static boolean togglePinnedRecipes() {
        boolean next = !PINNED_RECIPES.get();
        PINNED_RECIPES.set(next);
        SPEC.save();
        return next;
    }

    public static boolean toggleSmoothBookScroll() {
        boolean next = !SMOOTH_BOOK_SCROLL.get();
        SMOOTH_BOOK_SCROLL.set(next);
        SPEC.save();
        return next;
    }

    public static ButtonPosition cycleButtonPosition() {
        ButtonPosition[] values = ButtonPosition.values();
        ButtonPosition next = values[(BUTTON_POSITION.get().ordinal() + 1) % values.length];
        BUTTON_POSITION.set(next);
        SPEC.save();
        return next;
    }

    public static float transitionMultiplier() {
        return switch (TRANSITION_MODE.get()) {
            case NORMAL -> 1.0F;
            case FAST -> 0.45F;
            case INSTANT -> 0.01F;
        };
    }

    public static CameraPreset cycleCameraPreset() {
        CameraPreset next = switch (CAMERA_PRESET.get()) {
            case DEFAULT -> CameraPreset.SNAPPY;
            case SNAPPY -> CameraPreset.STATIC;
            case STATIC -> CameraPreset.INSTANT;
            default -> CameraPreset.DEFAULT;
        };
        applyCameraPreset(next);
        return next;
    }

    public static void applyCameraPreset(CameraPreset preset) {
        switch (preset) {
            case DEFAULT -> {
                TRANSITION_MODE.set(TransitionMode.NORMAL);
                BOOK_MOTION.set(true);
                BOOK_INSTANT_OPEN.set(false);
            }
            case SNAPPY -> {
                TRANSITION_MODE.set(TransitionMode.FAST);
                BOOK_MOTION.set(true);
                BOOK_INSTANT_OPEN.set(true);
            }
            case STATIC -> {
                TRANSITION_MODE.set(TransitionMode.NORMAL);
                BOOK_MOTION.set(false);
                BOOK_INSTANT_OPEN.set(false);
            }
            case INSTANT -> {
                TRANSITION_MODE.set(TransitionMode.INSTANT);
                BOOK_MOTION.set(false);
                BOOK_INSTANT_OPEN.set(true);
            }
            case CUSTOM -> {
                CAMERA_PRESET.set(CameraPreset.CUSTOM);
                SPEC.save();
                return;
            }
        }
        CAMERA_PRESET.set(preset);
        SPEC.save();
    }

    private static void syncCameraPreset() {
        TransitionMode t = TRANSITION_MODE.get();
        boolean bookMotion = BOOK_MOTION.get();
        boolean bookInstant = BOOK_INSTANT_OPEN.get();

        CameraPreset matched = CameraPreset.CUSTOM;
        if (t == TransitionMode.NORMAL && bookMotion && !bookInstant) {
            matched = CameraPreset.DEFAULT;
        } else if (t == TransitionMode.FAST && bookMotion && bookInstant) {
            matched = CameraPreset.SNAPPY;
        } else if (t == TransitionMode.NORMAL && !bookMotion && !bookInstant) {
            matched = CameraPreset.STATIC;
        } else if (t == TransitionMode.INSTANT && !bookMotion && bookInstant) {
            matched = CameraPreset.INSTANT;
        }
        CAMERA_PRESET.set(matched);
    }

    public static TransitionMode cycleTransitionMode() {
        TransitionMode[] values = TransitionMode.values();
        TransitionMode next = values[(TRANSITION_MODE.get().ordinal() + 1) % values.length];
        TRANSITION_MODE.set(next);
        syncCameraPreset();
        SPEC.save();
        return next;
    }

    public static boolean toggleBookMotion() {
        boolean next = !BOOK_MOTION.get();
        BOOK_MOTION.set(next);
        syncCameraPreset();
        SPEC.save();
        return next;
    }

    public static boolean toggleBookInstantOpen() {
        boolean next = !BOOK_INSTANT_OPEN.get();
        BOOK_INSTANT_OPEN.set(next);
        syncCameraPreset();
        SPEC.save();
        return next;
    }

    public static int setCameraOffset(int percent) {
        int clamped = Mth.clamp(percent, 0, 25);
        CAMERA_OFFSET.set(clamped);
        SPEC.save();
        return clamped;
    }

    public static int adjustCameraOffset(int delta) {
        return setCameraOffset(CAMERA_OFFSET.get() + delta);
    }

    public static void resetCameraSettings() {
        BOOK_SIDE.set(Side.RIGHT);
        CAMERA_OFFSET.set(13);
        PINNED_RECIPES.set(true);
        BOOK_MOTION.set(true);
        BOOK_INSTANT_OPEN.set(false);
        SMOOTH_BOOK_SCROLL.set(false);
        TRANSITION_MODE.set(TransitionMode.NORMAL);
        CAMERA_PRESET.set(CameraPreset.DEFAULT);
        SPEC.save();
    }

    public static boolean shouldUseVanilla(ResourceLocation blockId) {
        boolean base = VANILLA_MODE.get() || isBlockVanilla(blockId);
        return DiegesisPlus.isOneTimeOverrideHeld() ? !base : base;
    }

    public static boolean isBlockVanilla(ResourceLocation blockId) {
        if (blockId == null) {
            return false;
        }
        String fullId = blockId.toString();
        String namespace = blockId.getNamespace();
        for (String entry : VANILLA_BLOCKS.get()) {
            String trimmed = entry.trim();
            if (trimmed.equals(fullId) || trimmed.equals(namespace)) {
                return true;
            }
        }
        return false;
    }

    public static boolean toggleBlock(ResourceLocation id) {
        String key = id.toString();
        List<String> updated = new ArrayList<>();
        boolean removed = false;
        for (String entry : VANILLA_BLOCKS.get()) {
            String trimmed = entry.trim();
            if (trimmed.equals(key)) {
                removed = true;
            } else if (!trimmed.isEmpty()) {
                updated.add(trimmed);
            }
        }
        if (!removed) {
            updated.add(key);
        }
        VANILLA_BLOCKS.set(updated);
        SPEC.save();
        return !removed;
    }
}
