package com.oliver.erydon.client.model;

import com.oliver.erydon.Erydon;
import com.oliver.erydon.client.profile.ErydonLoadProfiler;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

public final class WindowArchModelLoadingPlugin implements ModelLoadingPlugin {

    @Override
    public void initialize(Context pluginContext) {
        DynamicBakedModelCache cache = new DynamicBakedModelCache();
        ModelParts.register(pluginContext, WindowArchModelLoadingPlugin::extraModels);

        pluginContext.modifyBlockModelAfterBake().register((nativeModel, context) -> {
            if (!BlockModelId.owned(context.state())) return nativeModel;
            ErydonModel model = ErydonModel.of(nativeModel);
            BlockModelId mid = BlockModelId.of(context.state());
            if (mid == null) {
                return model;
            }

            if (!Erydon.MOD_ID.equals(mid.id().getNamespace()) || !ErydonModelFamilyIndex.isWindowArchBlock(mid.id().getPath())) {
                return model;
            }

            return cache.wrap(mid, model, WindowArchBakedModel::new,
                    ErydonLoadProfiler.customWrapObserver("arch_windows", "inventory".equals(mid.variant())));
        });
    }

    private static List<Identifier> extraModels() {
        List<Identifier> models = new ArrayList<>();
        models.add(WindowArchBakedModel.MIRROR_MATERIAL_MODEL);
        for (String blockPath : ErydonModelFamilyIndex.get().archWindows()) {
            for (String suffix : WindowArchBakedModel.MODEL_SUFFIXES) {
                models.add(WindowArchBakedModel.modelId(blockPath, suffix));
            }
        }
        return models;
    }
}
