package com.oliver.erydon.client.model;

import com.oliver.erydon.Erydon;
import com.oliver.erydon.block.CasementWindowBlock;
import com.oliver.erydon.block.WindowArchBlock;
import com.oliver.erydon.block.WindowFrenchGeorgianBlock;
import com.oliver.erydon.migration.ErydonIdMigration;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.registries.BuiltInRegistries;
import com.oliver.erydon.client.profile.ErydonLoadProfiler;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

public final class ErydonFamilyModelLoadingPlugin implements ModelLoadingPlugin {
    private final DoubleColumnMeshBaker columnMeshes;

    public ErydonFamilyModelLoadingPlugin() { this(null); }

    public ErydonFamilyModelLoadingPlugin(DoubleColumnMeshBaker columnMeshes) {
        this.columnMeshes = columnMeshes;
    }

    @Override
    public void initialize(Context pluginContext) {
        DynamicBakedModelCache cache = new DynamicBakedModelCache();
        CorniceFittedCache fittedQuads = new CorniceFittedCache();
        var gothicWindows = new ConcurrentHashMap<String, WindowGothicBakedModel.Parts>();
        var corniceProfiles = new ConcurrentHashMap<String, List<GeometryQuad>>();
        EktabronMeshGeometry ektabronGeometry = new EktabronMeshGeometry();
        var archLayers = new ArchLayerBakedModel.Geometry();
        ModelParts.register(pluginContext, ErydonFamilyModelLoadingPlugin::extraModels);

        ModelParts.modify(pluginContext, (id, model, baker) -> {
            if (model != null && Erydon.MOD_ID.equals(id.getNamespace())
                    && id.getPath().startsWith(WindowGothicBakedModel.MODEL_PATH)) {
                WindowGothicBakedModel.prepare(gothicWindows, id, model);
                return model;
            }
            if (model != null && Erydon.MOD_ID.equals(id.getNamespace())
                    && (id.getPath().startsWith("block/window/arch/")
                    || id.getPath().startsWith("block/window/french_georgian/"))
                    && ArchitecturalModel.resolve(baker, id) instanceof ArchitecturalModel source) {
                ArchitecturalModel wall = null;
                String path = id.getPath();
                String withoutAge = path.endsWith("_aged") ? path.substring(0, path.length() - 5) : path;
                if (path.startsWith("block/window/arch/") && withoutAge.endsWith("_glass_lower")) {
                    String wallPath = withoutAge.substring(0, withoutAge.length() - "_glass_lower".length())
                            + "_wall" + (path.endsWith("_aged") ? "_aged" : "");
                    if (ArchitecturalModel.resolve(baker, Identifier.fromNamespaceAndPath(id.getNamespace(), wallPath))
                            instanceof ArchitecturalModel sibling) wall = sibling;
                }
                ErydonModel capped = WindowBottomCaps.wrap(model, source, source::sprite, net.minecraft.client.renderer.block.dispatch.BlockModelRotation.IDENTITY, id, wall);
                BlockState seed = windowSeed(id);
                if (seed == null) return capped;
                return withoutAge.endsWith("_sill")
                        ? WindowBottomRail.wrapSill(capped, source, source::sprite, net.minecraft.client.renderer.block.dispatch.BlockModelRotation.IDENTITY, id, seed)
                        : WindowBottomRail.wrapChild(capped, seed);
            }
            return model;
        });

        pluginContext.modifyBlockModelAfterBake().register((nativeModel, context) -> {
            if (!BlockModelId.owned(context.state())) return nativeModel;
            ErydonModel model = ErydonModel.of(nativeModel);
            BlockModelId mid = BlockModelId.of(context.state());
            if (mid == null || !Erydon.MOD_ID.equals(mid.id().getNamespace())) {
                return model;
            }

            String path = mid.id().getPath();
            boolean itemModel = "inventory".equals(mid.variant());
            if (path.contains("_arch_layer_")) {
                return wrap(cache, mid, model, wrapped -> new ArchLayerBakedModel(wrapped, archLayers,
                        path.replace("_arch_layer_", "_arch_")), "arch_layers", itemModel);
            }
            var casement = CasementWindowBlock.Style.fromPath(path);
            if (casement != null) {
                return wrap(cache, mid, model, wrapped -> new CasementWindowBakedModel(wrapped,
                        casement, itemModel, com.oliver.erydon.client.ErydonHighPolish.twoWayEnabled(),
                        material -> context.baker().materials().get(material, mid.id()::toString).sprite()), "casement_windows", itemModel);
            }
            if (ErydonModelFamilyIndex.isWindowGothicBlock(path) && !itemModel) {
                return wrap(cache, mid, model, wrapped -> new WindowGothicBakedModel(wrapped,
                        gothicWindows.computeIfAbsent(path, WindowGothicBakedModel.Parts::new),
                        com.oliver.erydon.client.ErydonHighPolish.twoWayEnabled()), "gothic_windows", false);
            }
            if (path.endsWith("_ektabron")) {
                return wrap(cache, mid, model, wrapped -> new EktabronBakedModel(wrapped, ektabronGeometry),
                        "ektabrons", itemModel);
            }
            if ("cornice_assembly".equals(path)) {
                return wrap(cache, mid, model, CorniceAssemblyBakedModel::new, "cornice_assemblies", itemModel);
            }
            if (path.endsWith("_column_circular_double") && !itemModel) {
                return wrap(cache, mid, model, wrapped -> columnMeshes == null
                        ? new DoubleCircularColumnBakedModel(wrapped)
                        : columnMeshes.wrap(wrapped, path, context.baker(), material -> context.baker().materials().get(material, mid.id()::toString).sprite()),
                        "double_circular_columns", false);
            }
            if (ErydonModelFamilyIndex.isColumnBlock(path)) {
                return wrap(cache, mid, model, ColumnBakedModel::new, "columns", itemModel);
            }
            if (ErydonModelFamilyIndex.isCorniceBlock(path)) {
                return wrap(cache, mid, model, wrapped -> {
                    List<GeometryQuad> volumes = null;
                    if (!itemModel && context.baker() != null) {
                        volumes = corniceProfiles.computeIfAbsent(path, blockPath -> {
                            Identifier straight = CorniceBakedModel.modelId(blockPath, "straight");
                            return ArchitecturalModel.resolve(context.baker(), straight) instanceof ArchitecturalModel profile
                                    ? CorniceProfileVolumes.bake(profile, profile::sprite, straight) : null;
                        });
                    }
                    return new CorniceBakedModel(wrapped, fittedQuads, volumes);
                }, "cornices", itemModel);
            }
            if (ErydonModelFamilyIndex.isCofferedCeilingBlock(path)) {
                return wrap(cache, mid, model, CeilingCofferedBakedModel::new, "coffered_ceilings", itemModel);
            }
            if (ErydonModelFamilyIndex.isLayerVerticalBlock(path)) {
                return wrap(cache, mid, model, LayerVerticalBakedModel::new, "layer_vertical", itemModel);
            }
            if (ErydonModelFamilyIndex.isSurroundBlock(path)) {
                return wrap(cache, mid, model, SurroundBakedModel::new, "surrounds", itemModel);
            }
            if (ErydonModelFamilyIndex.isWindowArchBlock(path)) {
                return wrap(cache, mid, model, wrapped -> new WindowArchBakedModel(wrapped,
                        com.oliver.erydon.client.ErydonHighPolish.usesHighPolish(mid.id().getNamespace(), path),
                        com.oliver.erydon.client.ErydonHighPolish.twoWayEnabled()), "arch_windows", itemModel);
            }
            if (ErydonModelFamilyIndex.isWindowFrenchGeorgianBlock(path)) {
                return wrap(cache, mid, model, wrapped -> new WindowFrenchGeorgianBakedModel(wrapped, path,
                        com.oliver.erydon.client.ErydonHighPolish.twoWayEnabled()), "french_georgian_windows", itemModel);
            }
            if (ErydonModelFamilyIndex.isArchRomanesqueBlock(path)) {
                return wrap(cache, mid, model, ArchRomanesqueBakedModel::new, "romanesque_arches", itemModel);
            }
            if (ErydonModelFamilyIndex.isArchModernBlock(path)) {
                return wrap(cache, mid, model, ArchRomanesqueBakedModel::new, "modern_arches", itemModel);
            }
            if (ErydonModelFamilyIndex.isArchGothicBlock(path)) {
                return wrap(cache, mid, model, ArchRomanesqueBakedModel::new, "gothic_arches", itemModel);
            }
            if (ErydonModelFamilyIndex.isArchGeorgianBlock(path)) {
                return wrap(cache, mid, model, ArchGeorgianBakedModel::new, "georgian_arches", itemModel);
            }
            if (ErydonModelFamilyIndex.isAlcoveBlock(path)) {
                return wrap(cache, mid, model, AlcoveBakedModel::new, "alcoves", itemModel);
            }
            return model;
        });
    }

    private static BlockState windowSeed(Identifier id) {
        String leaf = id.getPath().substring(id.getPath().lastIndexOf('/') + 1);
        boolean aged = leaf.endsWith("_aged");
        String base = aged ? leaf.substring(0, leaf.length() - 5) : leaf;
        String[] suffixes = id.getPath().startsWith("block/window/arch/")
                ? WindowArchBakedModel.MODEL_SUFFIXES : WindowFrenchGeorgianBakedModel.MODEL_SUFFIXES;
        for (String suffix : suffixes) {
            if (!base.endsWith("_" + suffix)) continue;
            String resourcePath = base.substring(0, base.length() - suffix.length() - 1) + (aged ? "_aged" : "");
            var block = BuiltInRegistries.BLOCK.getValue(Identifier.fromNamespaceAndPath(id.getNamespace(), ErydonIdMigration.canonicalPath(resourcePath)));
            if (block instanceof WindowArchBlock || block instanceof WindowFrenchGeorgianBlock) return block.defaultBlockState();
            break;
        }
        return null;
    }

    private static ErydonModel wrap(DynamicBakedModelCache cache,
                                   BlockModelId id,
                                   ErydonModel model,
                                   Function<ErydonModel, ErydonModel> factory,
                                   String family,
                                   boolean itemModel) {
        return cache.wrap(id, model, factory, ErydonLoadProfiler.customWrapObserver(family, itemModel));
    }

    private static List<Identifier> extraModels() {
        ErydonModelFamilyIndex index = ErydonModelFamilyIndex.get();
        List<Identifier> models = new ArrayList<>();
        models.add(WindowArchBakedModel.MIRROR_MATERIAL_MODEL);

        for (String blockPath : index.columns()) {
            for (String suffix : ColumnBakedModel.modelSuffixes(blockPath)) {
                models.add(ColumnBakedModel.modelId(blockPath, suffix));
            }
        }
        for (String blockPath : index.cornices()) {
            for (String suffix : CorniceBakedModel.modelSuffixes(blockPath)) {
                models.add(CorniceBakedModel.modelId(blockPath, suffix));
            }
        }
        models.addAll(cofferedCeilingModels(index));
        for (String blockPath : index.layerVertical()) {
            models.addAll(LayerVerticalBakedModel.modelIdsForBlock(blockPath));
        }
        for (String blockPath : index.surrounds()) {
            for (String suffix : SurroundBakedModel.modelSuffixes(blockPath)) {
                models.add(SurroundBakedModel.modelId(blockPath, suffix));
            }
        }
        for (String blockPath : index.archWindows()) {
            for (String suffix : WindowArchBakedModel.MODEL_SUFFIXES) {
                models.add(WindowArchBakedModel.modelId(blockPath, suffix));
            }
        }
        for (String blockPath : index.frenchGeorgianWindows()) {
            for (String suffix : WindowFrenchGeorgianBakedModel.MODEL_SUFFIXES) {
                models.add(WindowFrenchGeorgianBakedModel.modelId(blockPath, suffix));
            }
        }
        for (String blockPath : index.gothicWindows()) {
            for (String suffix : WindowGothicBakedModel.MODEL_SUFFIXES) {
                models.add(WindowGothicBakedModel.modelId(blockPath, suffix));
            }
        }
        for (String blockPath : index.romanesqueArches()) {
            for (String suffix : ArchRomanesqueBakedModel.modelSuffixes(blockPath)) {
                models.add(ArchRomanesqueBakedModel.modelId(blockPath, suffix));
            }
        }
        for (String blockPath : index.modernArches()) {
            for (String suffix : ArchRomanesqueBakedModel.modelSuffixes(blockPath)) {
                models.add(ArchRomanesqueBakedModel.modelId(blockPath, suffix));
            }
        }
        for (String blockPath : index.gothicArches()) {
            for (String suffix : ArchRomanesqueBakedModel.modelSuffixes(blockPath)) {
                models.add(ArchRomanesqueBakedModel.modelId(blockPath, suffix));
            }
        }
        for (String blockPath : index.georgianArches()) {
            for (String suffix : ArchGeorgianBakedModel.modelSuffixes(blockPath)) {
                models.add(ArchGeorgianBakedModel.modelId(blockPath, suffix));
            }
        }
        for (String blockPath : index.alcoves()) {
            for (String suffix : AlcoveBakedModel.modelSuffixes(blockPath)) {
                models.add(AlcoveBakedModel.modelId(blockPath, suffix));
            }
        }

        return models;
    }

    private static List<Identifier> cofferedCeilingModels(ErydonModelFamilyIndex index) {
        Set<Identifier> models = new LinkedHashSet<>();
        for (String blockPath : index.cofferedCeilings()) {
            for (Identifier modelId : CeilingCofferedBakedModel.modelIdsForBlock(blockPath)) {
                if (!isCorniceModel(modelId)) {
                    models.add(modelId);
                }
            }
        }
        return new ArrayList<>(models);
    }

    private static boolean isCorniceModel(Identifier id) {
        return Erydon.MOD_ID.equals(id.getNamespace()) && id.getPath().startsWith("block/cornice/");
    }
}
