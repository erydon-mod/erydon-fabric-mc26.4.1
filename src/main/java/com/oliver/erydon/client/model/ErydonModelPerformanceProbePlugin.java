package com.oliver.erydon.client.model;

import com.oliver.erydon.Erydon;
import com.oliver.erydon.client.profile.ErydonLoadProfiler;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelModifier;
import net.minecraft.resources.Identifier;

public final class ErydonModelPerformanceProbePlugin implements ModelLoadingPlugin {
    private static final Identifier SLOPE_MINI_CTM_PHASE = Identifier.fromNamespaceAndPath(Erydon.MOD_ID, "slope_mini_ctm");
    private static final Identifier PROBE_PHASE = Identifier.fromNamespaceAndPath(Erydon.MOD_ID, "model_performance_probe");

    @Override
    public void initialize(Context pluginContext) {
        if (!ErydonLoadProfiler.isEnabled()) {
            return;
        }

        ErydonLoadProfiler.beginModelReload();
        pluginContext.modifyBlockModelAfterBake().addPhaseOrdering(ModelModifier.WRAP_LAST_PHASE, PROBE_PHASE);
        pluginContext.modifyBlockModelAfterBake().addPhaseOrdering(SLOPE_MINI_CTM_PHASE, PROBE_PHASE);
        pluginContext.modifyBlockModelAfterBake().addPhaseOrdering(GothicArchCtmModelLoadingPlugin.REPEAT_CTM_PHASE, PROBE_PHASE);
        pluginContext.modifyBlockModelAfterBake().addPhaseOrdering(ModernArchCtmModelLoadingPlugin.REPEAT_CTM_PHASE, PROBE_PHASE);
        pluginContext.modifyBlockModelAfterBake().register(PROBE_PHASE, (nativeModel, context) -> {
            if (!BlockModelId.owned(context.state())) return nativeModel;
            ErydonModel model = ErydonModel.of(nativeModel);
            BlockModelId mid = BlockModelId.of(context.state());
            Identifier id = mid == null ? BlockModelId.of(context.state()).id() : mid.id();
            if (mid == null) {
                return model;
            }

            if (!Erydon.MOD_ID.equals(id.getNamespace())) {
                ErydonLoadProfiler.inspectFinalModel(mid, model);
                return model;
            }

            ErydonLoadProfiler.inspectFinalModel(mid, model);
            return model;
        });
    }
}
