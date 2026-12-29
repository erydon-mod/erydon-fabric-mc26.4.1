package com.oliver.erydon.client.model;

import com.oliver.erydon.Erydon;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;

/** Offset placed wall and Modern lights through their existing baked child models. */
public final class WallLightModelLoadingPlugin implements ModelLoadingPlugin {
    @Override public void initialize(Context pluginContext) {
        Map<ErydonModel, ErydonModel> wrapped = Collections.synchronizedMap(new IdentityHashMap<>());
        pluginContext.modifyBlockModelAfterBake().register((nativeModel, context) -> {
            if (!BlockModelId.owned(context.state())) return nativeModel;
            ErydonModel model = ErydonModel.of(nativeModel);
            BlockModelId id = BlockModelId.of(context.state());
            if (model == null || id == null
                    || !Erydon.MOD_ID.equals(id.id().getNamespace()) || "inventory".equals(id.variant())) return model;
            String path = id.id().getPath();
            if (!path.endsWith("_light_wall") && !path.endsWith("_light_modern")) return model;
            return wrapped.computeIfAbsent(model, WallLightBakedModel::new);
        });
    }
}
