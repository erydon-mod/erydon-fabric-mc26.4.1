package com.oliver.erydon.mixin.client;

import com.oliver.erydon.block.ShallowSlopeBlock;
import com.oliver.erydon.block.SlopeBlock;
import com.oliver.erydon.block.SlopeSteepBlock;
import com.oliver.erydon.block.SlopeVerticalBlock;
import com.oliver.erydon.block.SlopeVerticalLayerBlock;
import com.oliver.erydon.block.SlopeVerticalShallowBroadBlock;
import com.oliver.erydon.block.SlopeVerticalShallowNarrowBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.client.renderer.block.FluidRenderer;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.core.BlockPos;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

@Mixin(FluidRenderer.class)
abstract class FluidRendererMixin {

    // A single hook covers all four horizontal corner samples.
    @WrapOperation(method = "tesselate", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/block/FluidRenderer;calculateAverageHeight(Lnet/minecraft/client/renderer/block/BlockAndTintGetter;Lnet/minecraft/world/level/material/Fluid;FFFLnet/minecraft/core/BlockPos;)F"),
            require = 4)
    private float erydon$flattenSlopeCorner(FluidRenderer renderer, BlockAndTintGetter world, Fluid fluid,
            float current, float heightA, float heightB, BlockPos diagonal, Operation<Float> original,
            BlockAndTintGetter renderView, BlockPos pos, FluidRenderer.Output output, BlockState state, FluidState fluidState) {
        if (fluid == Fluids.WATER && erydon$isSlopeWaterSurface(state, fluidState)) {
            return fluidState.getOwnHeight();
        }
        return original.call(renderer, world, fluid, current, heightA, heightB, diagonal);
    }

    private boolean erydon$isSlopeWaterSurface(BlockState blockState, FluidState fluidState) {
        if (fluidState.getType() != Fluids.WATER) {
            return false;
        }

        return blockState.getBlock() instanceof SlopeBlock
                || blockState.getBlock() instanceof ShallowSlopeBlock
                || blockState.getBlock() instanceof SlopeSteepBlock
                || blockState.getBlock() instanceof SlopeVerticalBlock
                || blockState.getBlock() instanceof SlopeVerticalLayerBlock
                || blockState.getBlock() instanceof SlopeVerticalShallowBroadBlock
                || blockState.getBlock() instanceof SlopeVerticalShallowNarrowBlock;
    }
}
