package com.oliver.erydon.client.model;

import com.oliver.erydon.Erydon;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelModifier;
import net.minecraft.resources.Identifier;

public final class SlopeModelLoadingPlugin implements ModelLoadingPlugin {
    private static final Identifier MINI_CTM_PHASE = Identifier.fromNamespaceAndPath(Erydon.MOD_ID, "slope_mini_ctm");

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

            if (!Erydon.MOD_ID.equals(mid.id().getNamespace()) || !isSlopeBlock(mid.id().getPath())) {
                return model;
            }

            ErydonSlopeModelClassifier.Family family = familyForPath(mid.id().getPath());
            return switch (family) {
                case STEEP_LOWER, STEEP_UPPER -> cache.wrap(mid, model, wrapped -> new SlopeSteepBakedModel(wrapped, family));
                case STANDARD -> cache.wrap(mid, model, wrapped -> new SlopeBakedModel(wrapped, family));
                default -> model;
            };
        });
    }

    private static ErydonSlopeModelClassifier.Family familyForPath(String path) {
        if (path.contains("_slope_steep_upper")) {
            return ErydonSlopeModelClassifier.Family.STEEP_UPPER;
        }
        if (path.contains("_slope_steep_lower")) {
            return ErydonSlopeModelClassifier.Family.STEEP_LOWER;
        }
        return ErydonSlopeModelClassifier.Family.STANDARD;
    }

    private static boolean isSlopeBlock(String path) {
        return isNormalSlopeBlock(path) || isSteepSlopeBlock(path);
    }

    private static boolean isNormalSlopeBlock(String path) {
        if (path.startsWith("glazing_")) {
            return false;
        }
        return path.endsWith("_slope") || path.endsWith("_slope_aged");
    }

    private static boolean isSteepSlopeBlock(String path) {
        return path.contains("_slope_steep_lower") || path.contains("_slope_steep_upper");
    }
}
