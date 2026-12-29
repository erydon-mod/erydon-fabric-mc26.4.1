package com.oliver.erydon.client.model;

import com.oliver.erydon.Erydon;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelModifier;
import net.minecraft.resources.Identifier;

public final class ShallowSlopeModelLoadingPlugin implements ModelLoadingPlugin {
    private static final Identifier MINI_CTM_PHASE = Identifier.fromNamespaceAndPath(Erydon.MOD_ID, "shallow_slope_mini_ctm");

    @Override
    public void initialize(Context pluginContext) {
        DynamicBakedModelCache cache = new DynamicBakedModelCache();

        pluginContext.modifyBlockModelAfterBake().addPhaseOrdering(ModelModifier.WRAP_LAST_PHASE, MINI_CTM_PHASE);
        pluginContext.modifyBlockModelAfterBake().register(MINI_CTM_PHASE, (nativeModel, context) -> {
            if (!BlockModelId.owned(context.state())) return nativeModel;
            ErydonModel model = ErydonModel.of(nativeModel);
            BlockModelId mid = BlockModelId.of(context.state());
            if (mid == null) {
                return model;
            }

            if (!Erydon.MOD_ID.equals(mid.id().getNamespace()) || !isShallowSlopeBlock(mid.id().getPath())) {
                return model;
            }

            ErydonSlopeModelClassifier.Family family = mid.id().getPath().contains("_slope_shallow_upper")
                    ? ErydonSlopeModelClassifier.Family.SHALLOW_UPPER
                    : ErydonSlopeModelClassifier.Family.SHALLOW_LOWER;
            return cache.wrap(mid, model, wrapped -> new ShallowSlopeBakedModel(wrapped, family));
        });
    }

    private static boolean isShallowSlopeBlock(String path) {
        return path.contains("_slope_shallow_lower") || path.contains("_slope_shallow_upper");
    }
}
