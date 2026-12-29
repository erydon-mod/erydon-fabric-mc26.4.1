package com.oliver.erydon.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.oliver.erydon.client.particle.BlockBreakParticleBudget;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.client.particle.TerrainParticle;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.shapes.Shapes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Cap break debris only; mining hits and other namespaces retain the vanilla path. */
@Mixin(ClientLevel.class)
public abstract class BlockBreakParticlesMixin {
    @WrapOperation(method = "addDestroyBlockEffect", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/phys/shapes/VoxelShape;forAllBoxes(Lnet/minecraft/world/phys/shapes/Shapes$DoubleLineConsumer;)V"))
    private void erydon$boundedBreakDebris(VoxelShape shape, Shapes.DoubleLineConsumer vanilla,
                                             Operation<Void> original, BlockPos pos, BlockState state) {
        if (!"erydon".equals(BuiltInRegistries.BLOCK.getKey(state.getBlock()).getNamespace())) {
            original.call(shape, vanilla);
            return;
        }
        ClientLevel world = (ClientLevel) (Object) this;
        var engine = Minecraft.getInstance().particleEngine;
        BlockBreakParticleBudget.emit(shape, (x, y, z, vx, vy, vz) ->
                engine.add(new TerrainParticle(world, pos.getX() + x, pos.getY() + y, pos.getZ() + z,
                        vx, vy, vz, state, pos)));
    }
}
