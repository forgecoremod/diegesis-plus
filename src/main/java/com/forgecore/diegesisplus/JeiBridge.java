package com.forgecore.diegesisplus;

import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Optional;

public final class JeiBridge {
    private static volatile Object capturedJeiRuntime;
    private static boolean jeiLookupTried;
    private static Method jeiInternalGetter;

    private JeiBridge() {
    }

    public static void captureJeiRuntime(Object runtime) {
        if (runtime != null) {
            capturedJeiRuntime = runtime;
        }
    }

    public static boolean hasViewer() {
        ModList mods = ModList.get();
        return mods != null && (mods.isLoaded("jei") || mods.isLoaded("emi"));
    }

    public static boolean showRecipes(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        ItemStack single = stack.copyWithCount(1);
        if (showInJei(single, "OUTPUT")) {
            return true;
        }
        return showInEmi(single, "displayRecipes");
    }

    public static boolean showUses(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        ItemStack single = stack.copyWithCount(1);
        if (showInJei(single, "INPUT")) {
            return true;
        }
        return showInEmi(single, "displayUses");
    }

    private static boolean showInJei(ItemStack stack, String roleName) {
        ModList mods = ModList.get();
        if (mods == null || !mods.isLoaded("jei")) {
            return false;
        }
        Object runtime = resolveJeiRuntime();
        if (runtime == null) {
            return false;
        }
        try {
            Class<?> roleClass = Class.forName("mezz.jei.api.recipe.RecipeIngredientRole");
            Object role = Enum.valueOf(roleClass.asSubclass(Enum.class), roleName);

            Class<?> vanillaTypesClass = Class.forName("mezz.jei.api.constants.VanillaTypes");
            Field itemStackField = vanillaTypesClass.getField("ITEM_STACK");
            Object itemStackType = itemStackField.get(null);

            Object helpers = runtime.getClass().getMethod("getJeiHelpers").invoke(runtime);
            Object focusFactory = helpers.getClass().getMethod("getFocusFactory").invoke(helpers);
            Object focus = invokeCreateFocus(focusFactory, role, itemStackType, stack);
            if (focus == null) {
                return false;
            }

            Object recipesGui = runtime.getClass().getMethod("getRecipesGui").invoke(runtime);
            return invokeShowFocus(recipesGui, focus);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static Object resolveJeiRuntime() {
        if (capturedJeiRuntime != null) {
            return capturedJeiRuntime;
        }
        if (!jeiLookupTried) {
            jeiLookupTried = true;
            try {
                Class<?> internal = Class.forName("mezz.jei.common.Internal");
                for (String name : new String[]{"getOptionalJeiRuntime", "getJeiRuntime"}) {
                    try {
                        jeiInternalGetter = internal.getMethod(name);
                        break;
                    } catch (NoSuchMethodException ignored) {
                    }
                }
            } catch (ClassNotFoundException ignored) {
            }
        }
        if (jeiInternalGetter != null) {
            try {
                Object result = jeiInternalGetter.invoke(null);
                if (result instanceof Optional<?> opt) {
                    return opt.orElse(null);
                }
                return result;
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static Object invokeCreateFocus(Object focusFactory, Object role, Object type, ItemStack stack) throws ReflectiveOperationException {
        for (Method m : focusFactory.getClass().getMethods()) {
            if ("createFocus".equals(m.getName()) && m.getParameterCount() == 3) {
                return m.invoke(focusFactory, role, type, stack);
            }
        }
        return null;
    }

    private static boolean invokeShowFocus(Object recipesGui, Object focus) throws ReflectiveOperationException {
        for (Method m : recipesGui.getClass().getMethods()) {
            if ("show".equals(m.getName()) && m.getParameterCount() == 1) {
                Class<?> param = m.getParameterTypes()[0];
                if (param.isInstance(focus)) {
                    m.invoke(recipesGui, focus);
                    return true;
                }
                if (List.class.isAssignableFrom(param)) {
                    m.invoke(recipesGui, List.of(focus));
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean showInEmi(ItemStack stack, String methodName) {
        ModList mods = ModList.get();
        if (mods == null || !mods.isLoaded("emi")) {
            return false;
        }
        try {
            Class<?> emiStackClass = Class.forName("dev.emi.emi.api.stack.EmiStack");
            Method ofMethod = emiStackClass.getMethod("of", ItemStack.class);
            Object emiStack = ofMethod.invoke(null, stack);

            Class<?> emiApiClass = Class.forName("dev.emi.emi.api.EmiApi");
            for (Method m : emiApiClass.getMethods()) {
                if (methodName.equals(m.getName()) && m.getParameterCount() == 1 && m.getParameterTypes()[0].isInstance(emiStack)) {
                    m.invoke(null, emiStack);
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }
}
