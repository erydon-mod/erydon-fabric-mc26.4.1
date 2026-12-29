package com.oliver.erydon.mixin.client.compat.continuity;

import com.oliver.erydon.client.model.SynapheiaModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelModifier;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import com.oliver.erydon.client.model.BlockModelId;
import com.oliver.erydon.client.profile.ErydonLoadProfiler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Suppress only Continuity's CTM pass on placed models handled by Synapheia. */
@Pseudo
@Mixin(targets = "me.pepperbell.continuity.client.resource.ModelWrappingHandler", remap = false)
public abstract class SynapheiaOwnershipMixin {
    @ModifyVariable(method = "lambda$init$3", at = @At("HEAD"), ordinal = 0,
            argsOnly = true, require = 0, remap = false)
    private static boolean erydon$keepSynapheiaCtmSinglePass(boolean enabled, boolean ctm, boolean emissive,
                                                                 BlockStateModel model, ModelModifier.AfterBakeBlock.Context context) {
        if (!enabled || !BlockModelId.owned(context.state())) return enabled;
        if (!SynapheiaModelLoadingPlugin.ownsCtmModel(BlockModelId.of(context.state()))) return true;
        ErydonLoadProfiler.continuitySkipRequested("synapheia_ownership");
        ErydonLoadProfiler.continuitySkipApplied("synapheia_ownership", 1);
        return false;
    }
}
