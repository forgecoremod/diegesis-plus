package com.forgecore.diegesisplus.mixin.core;

import com.forgecore.diegesisplus.DiegesisPlusConfig;
import com.pockyl.diegesis.api.station.StationType;
import com.pockyl.diegesis.impl.client.ClientStation;
import com.pockyl.diegesis.impl.client.DiegesisClientRuntime;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = DiegesisClientRuntime.class, remap = false)
public abstract class DiegesisClientRuntimeMixin {

    @Inject(
            method = "mayOpen(Lnet/minecraft/client/player/LocalPlayer;Lcom/pockyl/diegesis/api/station/StationType;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Z)Z",
            at = @At("HEAD"),
            cancellable = true
    )
    private static void diegesisplus$skipBlockStation(
            LocalPlayer player,
            StationType type,
            BlockPos pos,
            BlockState state,
            boolean byUse,
            CallbackInfoReturnable<Boolean> cir
    ) {
        if (DiegesisPlusConfig.shouldUseVanilla(BuiltInRegistries.BLOCK.getKey(state.getBlock()))) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "mayOpenHeld", at = @At("HEAD"), cancellable = true, require = 0)
    private static void diegesisplus$skipHeldStation(
            LocalPlayer player,
            StationType type,
            InteractionHand hand,
            ItemStack stack,
            boolean offered,
            CallbackInfoReturnable<Boolean> cir
    ) {
        if (DiegesisPlusConfig.shouldUseVanilla(BuiltInRegistries.ITEM.getKey(stack.getItem()))) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "onInteractEntity", at = @At("HEAD"), cancellable = true, require = 0)
    private static void diegesisplus$skipEntityStation(
            LocalPlayer player,
            InteractionHand hand,
            Entity entity,
            CallbackInfoReturnable<InteractionResult> cir
    ) {
        if (entity != null && DiegesisPlusConfig.shouldUseVanilla(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()))) {
            cir.setReturnValue(null);
        }
    }

    @Inject(method = "openMount", at = @At("HEAD"), cancellable = true, require = 0)
    private static void diegesisplus$skipMountStation(
            LocalPlayer player,
            Entity entity,
            CallbackInfoReturnable<ClientStation> cir
    ) {
        if (entity != null && DiegesisPlusConfig.shouldUseVanilla(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()))) {
            cir.setReturnValue(null);
        }
    }
}
