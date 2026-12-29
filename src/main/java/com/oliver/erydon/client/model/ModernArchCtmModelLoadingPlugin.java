package com.oliver.erydon.client.model;

import com.oliver.erydon.Erydon;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelModifier;
import net.minecraft.resources.Identifier;

/** Applies Modern arch world projection before the final Synapheia pass. */
public final class ModernArchCtmModelLoadingPlugin implements ModelLoadingPlugin {
    static final Identifier REPEAT_CTM_PHASE = Identifier.fromNamespaceAndPath(Erydon.MOD_ID, "modern_arch_repeat_ctm");

    @Override
    public void initialize(Context pluginContext) {
        pluginContext.modifyBlockModelAfterBake().addPhaseOrdering(ModelModifier.WRAP_LAST_PHASE, REPEAT_CTM_PHASE);
        pluginContext.modifyBlockModelAfterBake().register(REPEAT_CTM_PHASE, (model, context) -> {
            if (!BlockModelId.owned(context.state())) return model;
            BlockModelId modelId = BlockModelId.of(context.state());
            if (modelId == null
                    || !isWorldModernArchModel(modelId)) {
                return model;
            }
            if (model == null) {
                return null;
            }
            String ctmSet = ErydonCtmService.get(null).modernArchCtmSetName(modelId.id().getPath());
            return ctmSet == null ? model : new ArchRepeatCtmRenderer(
                    ErydonModel.of(model), ctmSet, ArchRepeatCtmRenderer.Family.MODERN);
        });
    }

    static boolean isWorldModernArchModel(BlockModelId id) {
        if (!Erydon.MOD_ID.equals(id.id().getNamespace()) || "inventory".equals(id.variant())) {
            return false;
        }
        return ErydonModelFamilyIndex.isArchModernBlock(id.id().getPath());
    }
}
