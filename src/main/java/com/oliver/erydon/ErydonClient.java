package com.oliver.erydon;

import com.oliver.erydon.client.ErydonConfigNetworkingClient;
import com.oliver.erydon.client.CollectionResourcePackNotice;
import com.oliver.erydon.client.model.CopingModelLoadingPlugin;
import com.oliver.erydon.client.model.CoverModelLoadingPlugin;
import com.oliver.erydon.client.model.ErydonCtmService;
import com.oliver.erydon.client.model.ErydonFamilyModelLoadingPlugin;
import com.oliver.erydon.client.model.DoubleColumnMeshBaker;
import com.oliver.erydon.client.model.ErydonModelPerformanceProbePlugin;
import com.oliver.erydon.client.model.ErydonRawModelLoadingPlugin;
import com.oliver.erydon.client.model.ErydonSharedBakedGeometryPlugin;
import com.oliver.erydon.client.model.ErydonSlopeModelLoadingPlugin;
import com.oliver.erydon.client.model.GeorgianWallSlopeModelLoadingPlugin;
import com.oliver.erydon.client.model.GlazingSlopeModelLoadingPlugin;
import com.oliver.erydon.client.model.GothicArchCtmModelLoadingPlugin;
import com.oliver.erydon.client.model.ModernArchCtmModelLoadingPlugin;
import com.oliver.erydon.client.model.SynapheiaModelLoadingPlugin;
import com.oliver.erydon.client.profile.ErydonLoadProfiler;
import com.oliver.erydon.client.tooltip.ErydonTooltipClient;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.PreparableModelLoadingPlugin;



public final class ErydonClient implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        ErydonConfigNetworkingClient.register();
        com.oliver.erydon.client.AuthoredSettingsNetworkingClient.register();
        CollectionResourcePackNotice.register();
        ModelLoadingPlugin.register(new CoverModelLoadingPlugin());
        if (Boolean.getBoolean("erydon.debug.disable_raw_model_loader")) {
            Erydon.LOGGER.warn("[{}] Raw authoring model loader disabled by debug flag.", Erydon.MOD_ID);
        } else {
            PreparableModelLoadingPlugin.register((shared, executor) -> ErydonRawModelLoadingPlugin.load(shared.resourceManager(), executor), new ErydonRawModelLoadingPlugin());
        }
        com.oliver.erydon.client.model.SurfaceMeshes.register();
        com.oliver.erydon.client.model.WindowMeshBaker.register();
        ModelLoadingPlugin.register(new ErydonSharedBakedGeometryPlugin());
        PreparableModelLoadingPlugin.register((shared, executor) -> DoubleColumnMeshBaker.load(shared.resourceManager(), executor),
                (prepared, context) -> new ErydonFamilyModelLoadingPlugin(prepared)
                        .initialize(context));
        PreparableModelLoadingPlugin.register((shared, executor) -> CopingModelLoadingPlugin.load(shared.resourceManager(), executor),
                new CopingModelLoadingPlugin());
        ModelLoadingPlugin.register(new ErydonSlopeModelLoadingPlugin());
        PreparableModelLoadingPlugin.register((shared, executor) -> GlazingSlopeModelLoadingPlugin.load(shared.resourceManager(), executor),
                new GlazingSlopeModelLoadingPlugin());
        PreparableModelLoadingPlugin.register(
                (shared, executor) -> GeorgianWallSlopeModelLoadingPlugin.load(shared.resourceManager(), executor),
                new GeorgianWallSlopeModelLoadingPlugin()
        );
        ModelLoadingPlugin.register(new GothicArchCtmModelLoadingPlugin());
        ModelLoadingPlugin.register(new ModernArchCtmModelLoadingPlugin());
        ModelLoadingPlugin.register(new com.oliver.erydon.client.model.WallLightModelLoadingPlugin());
        com.oliver.erydon.client.model.PilasterModel.register();
        com.oliver.erydon.client.model.GothicWallModel.register();
        SynapheiaModelLoadingPlugin.register();
        ErydonCtmService.registerReloadListener();
        if (ErydonLoadProfiler.isEnabled()) {
            ModelLoadingPlugin.register(new ErydonModelPerformanceProbePlugin());
            ErydonLoadProfiler.registerClientReloadListener();
        }
        registerSharedGeometryBenchmarkHarness();
        ErydonTooltipClient.init();

        // 26.4 selects the render pass from the baked material and sprite alpha.
        // Unmodified window colours no longer need a per-block tint provider.
    }

    private static void registerSharedGeometryBenchmarkHarness() {
        if (!Boolean.getBoolean("erydon.shared_geometry.benchmark")) {
            return;
        }
        try {
            Class.forName("com.oliver.erydon.client.profile.ErydonSharedGeometryBenchmarkHarness")
                    .getMethod("register")
                    .invoke(null);
        } catch (ReflectiveOperationException | LinkageError exception) {
            Erydon.LOGGER.warn(
                    "[{}] Shared-geometry benchmark harness was requested but is unavailable.",
                    Erydon.MOD_ID,
                    exception
            );
        }
    }
}
