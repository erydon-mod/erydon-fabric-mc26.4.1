package com.oliver.erydon.client.model;

import com.oliver.erydon.Erydon;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelModifier;
import net.minecraft.resources.Identifier;

public final class SlopeVerticalModelLoadingPlugin implements ModelLoadingPlugin {
    private static final Identifier MINI_CTM_PHASE = Identifier.fromNamespaceAndPath(Erydon.MOD_ID, "vertical_slope_mini_ctm");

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

            if (!Erydon.MOD_ID.equals(mid.id().getNamespace()) || !isVerticalSlopeBlock(mid.id().getPath())) {
                return model;
            }

            ErydonSlopeModelClassifier.Family family = familyForPath(mid.id().getPath());
            return cache.wrap(mid, model, wrapped -> new SlopeVerticalBakedModel(wrapped, family));
        });
    }

    private static ErydonSlopeModelClassifier.Family familyForPath(String path) {
        if (path.contains("_slope_vertical_shallow_broad")) {
            return ErydonSlopeModelClassifier.Family.VERTICAL_SHALLOW_BROAD;
        }
        if (path.contains("_slope_vertical_shallow_narrow")) {
            return ErydonSlopeModelClassifier.Family.VERTICAL_SHALLOW_NARROW;
        }
        return ErydonSlopeModelClassifier.Family.VERTICAL;
    }

    private static boolean isVerticalSlopeBlock(String path) {
        if (path.startsWith("glazing_")) {
            return false;
        }
        return (path.contains("_slope_vertical")
                && !path.contains("_slope_vertical_shallow_"))
                || isShallowVerticalSlopeBlock(path);
    }

    private static boolean isShallowVerticalSlopeBlock(String path) {
        return path.contains("_slope_vertical_shallow_broad")
                || path.contains("_slope_vertical_shallow_narrow");
    }
}
