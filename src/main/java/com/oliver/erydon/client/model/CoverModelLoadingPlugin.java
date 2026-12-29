package com.oliver.erydon.client.model;

import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.minecraft.resources.Identifier;

public final class CoverModelLoadingPlugin implements ModelLoadingPlugin {

    @Override
    public void initialize(Context pluginContext) {
        pluginContext.modifyBlockModelAfterBake().register((nativeModel, context) -> {
            if (!BlockModelId.owned(context.state())) return nativeModel;
            ErydonModel model = ErydonModel.of(nativeModel);
            BlockModelId mid = BlockModelId.of(context.state());
            Identifier id = mid == null ? BlockModelId.of(context.state()).id() : mid.id();
            if (id == null) return model;

            // Blockstate models: erydon:cover_*#facing=...,size=...,finish=...
            boolean isCoverBlockState =
                    (mid != null)
                            && "erydon".equals(mid.id().getNamespace())
                            && ( "cover_white".equals(mid.id().getPath())
                            || "cover_black".equals(mid.id().getPath())
                            || "cover_bronze".equals(mid.id().getPath())
                            || "cover_silver".equals(mid.id().getPath()) );

            // Raw json models: erydon:block/cover/cover/cover_*_...
            boolean isCoverJson =
                    "erydon".equals(id.getNamespace())
                            && (id.getPath().startsWith("block/cover/cover/cover_white")
                            || id.getPath().startsWith("block/cover/cover/cover_black")
                            || id.getPath().startsWith("block/cover/cover/cover_bronze")
                            || id.getPath().startsWith("block/cover/cover/cover_silver"));

            if (isCoverBlockState || isCoverJson) {
                return new CoverBakedModel(model);
            }
            return model;
        });
    }
}
