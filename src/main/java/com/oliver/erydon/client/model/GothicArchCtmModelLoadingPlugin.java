package com.oliver.erydon.client.model;

import com.oliver.erydon.Erydon;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelModifier;
import net.minecraft.resources.Identifier;

/** Applies Gothic arch world projection before the final Synapheia pass. */
public final class GothicArchCtmModelLoadingPlugin implements ModelLoadingPlugin {
    static final Identifier REPEAT_CTM_PHASE = Identifier.fromNamespaceAndPath(Erydon.MOD_ID, "gothic_arch_repeat_ctm");

    @Override
    public void initialize(Context pluginContext) {
        pluginContext.modifyBlockModelAfterBake().addPhaseOrdering(ModelModifier.WRAP_LAST_PHASE, REPEAT_CTM_PHASE);
        pluginContext.modifyBlockModelAfterBake().register(REPEAT_CTM_PHASE, (nativeModel, context) -> {
            if (!BlockModelId.owned(context.state())) return nativeModel;
            ErydonModel model = ErydonModel.of(nativeModel);
            BlockModelId modelId = BlockModelId.of(context.state());
            if (modelId == null
                    || !isWorldGothicArchModel(modelId)) {
                return model;
            }
            if (model == null) {
                return null;
            }
            String ctmSet = ErydonCtmService.get(null).gothicArchCtmSetName(modelId.id().getPath());
            return ctmSet == null ? model : new ArchRepeatCtmRenderer(
                    model, ctmSet, ArchRepeatCtmRenderer.Family.GOTHIC);
        });
    }

    static boolean isWorldGothicArchModel(BlockModelId id) {
        if (!Erydon.MOD_ID.equals(id.id().getNamespace()) || "inventory".equals(id.variant())) {
            return false;
        }
        return ErydonModelFamilyIndex.isArchGothicBlock(id.id().getPath());
    }
}
