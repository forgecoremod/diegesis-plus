package com.forgecore.diegesisplus.mixin;

import net.neoforged.fml.loading.LoadingModList;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.service.MixinService;

import java.io.InputStream;
import java.util.List;
import java.util.Set;

public final class ModMixinPlugin implements IMixinConfigPlugin {
    @Override
    public void onLoad(String mixinPackage) {
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (mixinClassName.endsWith(".JeiRuntimeMixin")) {
            return isModOrClassPresent("jei", targetClassName);
        }
        if (mixinClassName.contains(".mixin.vanilla.")) {
            return isModOrClassPresent("handson_vanilla", targetClassName);
        }
        if (mixinClassName.contains(".mixin.delight.")) {
            return isModOrClassPresent("handson_delight", targetClassName);
        }
        if (mixinClassName.contains(".mixin.letsdo.")) {
            return isModOrClassPresent("handson_letsdo", targetClassName);
        }
        return true;
    }

    private static boolean isModOrClassPresent(String modId, String targetClassName) {
        LoadingModList mods = LoadingModList.get();
        if (mods != null && mods.getModFileById(modId) != null) {
            return true;
        }
        if (targetClassName == null || targetClassName.isEmpty()) {
            return false;
        }
        String resource = targetClassName.replace('.', '/') + ".class";
        try (InputStream stream = MixinService.getService().getResourceAsStream(resource)) {
            return stream != null;
        } catch (Exception ignored) {
            return false;
        }
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }
}
