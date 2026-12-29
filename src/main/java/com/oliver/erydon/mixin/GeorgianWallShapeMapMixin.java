package com.oliver.erydon.mixin;

import com.oliver.erydon.block.DiagonalWallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.Function;

@Mixin(WallBlock.class)
public abstract class GeorgianWallShapeMapMixin {
    // The only readers of these two maps are WallBlock's outline and collision
    // methods. Georgian walls override both to account for slopes and diagonals.
    @Inject(method = "makeShapes", at = @At("HEAD"), cancellable = true, require = 0)
    private void erydon$skipUnusedWallShapes(CallbackInfoReturnable<Function<BlockState, VoxelShape>> callback) {
        if (((Object) this).getClass() == DiagonalWallBlock.class) {
            callback.setReturnValue(ignored -> net.minecraft.world.phys.shapes.Shapes.empty());
        }
    }
}
