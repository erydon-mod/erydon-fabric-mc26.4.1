package com.oliver.erydon.client.model;

import com.oliver.erydon.Erydon;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelModifier;
import net.fabricmc.fabric.api.client.model.loading.v1.PreparableModelLoadingPlugin;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.resources.Identifier;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

public final class SynapheiaModelLoadingPlugin
        implements PreparableModelLoadingPlugin<SynapheiaManifest.Prepared> {
    static final Identifier CTM_PHASE = Identifier.fromNamespaceAndPath(Erydon.MOD_ID, "synapheia_ctm");

    public static void register() {
        PreparableModelLoadingPlugin.register((shared, executor) -> SynapheiaModelLoadingPlugin.load(shared.resourceManager(), executor),
                new SynapheiaModelLoadingPlugin());
    }

    public static CompletableFuture<SynapheiaManifest.Prepared> load(ResourceManager manager, Executor executor) {
        boolean metricsEnabled = SynapheiaMetrics.enabled();
        long startedNanos = metricsEnabled ? System.nanoTime() : 0L;
        if (metricsEnabled) {
            SynapheiaMetrics.event("resource_reload_phase", SynapheiaMode.SYNAPHEIA, 0L, fields(
                    "phase", "ctm_rule_prepare", "state", "start", "duration_ns", 0L
            ));
        }
        return CompletableFuture.supplyAsync(() -> {
            try {
                SynapheiaManifest.Prepared prepared = SynapheiaManifest.load(manager);
                return metricsEnabled
                        ? prepared.withDuration(System.nanoTime() - startedNanos)
                        : prepared;
            } catch (RuntimeException exception) {
                String reason = exception.getMessage() == null || exception.getMessage().isBlank()
                        ? exception.getClass().getSimpleName()
                        : exception.getMessage();
                if (metricsEnabled) {
                    SynapheiaMetrics.event("ctm_rule_parsed", SynapheiaMode.SYNAPHEIA, 0L, fields(
                            "rule_id", "<active-resource-stack>", "method", "unknown", "status", "rejected",
                            "reason", reason
                    ));
                }
                Erydon.LOGGER.error("[{}] Synapheia cannot load the active CTM rules: {}", Erydon.MOD_ID, reason);
                throw exception;
            }
        }, executor);
    }

    /** Returns whether Synapheia will wrap this placed ERYDON block model. */
    public static boolean ownsCtmModel(BlockModelId placedModel) {
        if (placedModel == null
                || !Erydon.MOD_ID.equals(placedModel.id().getNamespace())
                || "inventory".equals(placedModel.variant())) {
            return false;
        }
        Identifier blockId = placedModel.id();
        return SynapheiaService.current().planFor(blockId) != null;
    }

    @Override
    public void initialize(SynapheiaManifest.Prepared prepared,
                                        ModelLoadingPlugin.Context pluginContext) {
        SynapheiaService.Snapshot snapshot = SynapheiaService.publish(prepared);
        DynamicInventoryModel.register(pluginContext, snapshot);
        DynamicBakedModelCache sharedStateModels = new DynamicBakedModelCache();
        pluginContext.modifyBlockModelAfterBake().addPhaseOrdering(
                ErydonSlopeModelLoadingPlugin.MINI_CTM_PHASE, CTM_PHASE);
        pluginContext.modifyBlockModelAfterBake().addPhaseOrdering(
                GothicArchCtmModelLoadingPlugin.REPEAT_CTM_PHASE, CTM_PHASE);
        pluginContext.modifyBlockModelAfterBake().addPhaseOrdering(
                ModernArchCtmModelLoadingPlugin.REPEAT_CTM_PHASE, CTM_PHASE);
        pluginContext.modifyBlockModelAfterBake().register(CTM_PHASE, (nativeModel, context) -> {
            if (!BlockModelId.owned(context.state())) return nativeModel;
            ErydonModel model = ErydonModel.of(nativeModel);
            BlockModelId modelId = BlockModelId.of(context.state());
            if (model == null || modelId == null
                    || !Erydon.MOD_ID.equals(modelId.id().getNamespace())) {
                return model;
            }
            Identifier blockId = Identifier.fromNamespaceAndPath(modelId.id().getNamespace(), modelId.id().getPath());
            SynapheiaBlockPlan plan = snapshot.planFor(blockId);
            if (plan == null) {
                return model;
            }
            if (ErydonSlopeModelClassifier.isVerticalLayerPath(blockId.getPath())
                    || model instanceof CasementWindowBakedModel
                    || model instanceof WindowGothicBakedModel || model instanceof WindowFrenchGeorgianBakedModel) {
                // These families select their parts from the live render state and neighbours.
                return sharedStateModels.wrap(modelId, model,
                        wrapped -> new SynapheiaRepeatBakedModel(wrapped, modelId, plan, snapshot));
            }
            return new SynapheiaRepeatBakedModel(model, modelId, plan, snapshot);
        });
    }

    private static Map<String, Object> fields(Object... entries) {
        Map<String, Object> fields = new LinkedHashMap<>();
        for (int index = 0; index < entries.length; index += 2) {
            fields.put((String) entries[index], entries[index + 1]);
        }
        return fields;
    }
}
