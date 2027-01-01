package com.oliver.erydon.client.model;

import com.google.common.base.Suppliers;
import com.oliver.erydon.Erydon;
import com.oliver.erydon.mixin.client.CuboidItemModelAccessor;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.renderer.v1.Renderer;
import net.fabricmc.fabric.api.client.renderer.v1.sprite.SpriteFinder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.item.CuboidItemModelWrapper;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.item.ModelRenderProperties;
import net.minecraft.client.resources.model.geometry.QuadCollection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;

/**
 * Item models have their own bake pipeline. Many procedural blocks intentionally
 * have an empty cuboid parent, with display transforms and a particle texture.
 * Build their native item geometry once on first use, after this reload's
 * auxiliary models and sprite finders are available. Each reload owns its cache.
 */
final class DynamicInventoryModel {
    private DynamicInventoryModel() {}

    static void register(ModelLoadingPlugin.Context plugin, SynapheiaService.Snapshot snapshot) {
        plugin.modifyItemModelAfterBake().register((original, context) -> {
            var id = context.itemId();
            if (!Erydon.MOD_ID.equals(id.getNamespace())
                    || !(original instanceof CuboidItemModelWrapper)
                    || !(context.sourceModel() instanceof CuboidItemModelWrapper.Unbaked source)
                    || !source.model().equals(id.withPrefix("item/"))
                    || !(BuiltInRegistries.ITEM.getValue(id) instanceof BlockItem blockItem)) return original;

            var vanilla = (CuboidItemModelAccessor) original;
            var plan = snapshot.planFor(id);
            var grout = plan == null ? null : plan.previewGroutRule();
            boolean procedural = vanilla.erydon$quads().isEmpty()
                    || id.getPath().contains("_arch_layer_") && !id.getPath().endsWith("_arch_layer_modern")
                    || GlazingSlopeModelLoadingPlugin.hasModel(id.getPath());
            // Preserve custom tints and resource-pack poses. Avoid rebuilding unaffected models.
            var transforms = vanilla.erydon$properties().transforms();
            if (!procedural && grout == null && !id.getPath().endsWith("_arch_layer_modern")
                    && InventoryIcon.fit(id.getPath(), transforms) == transforms) {
                return original;
            }
            var model = Suppliers.memoize(() -> bake(original, vanilla, blockItem, procedural, grout));
            return (state, stack, resolver, display, level, owner, seed) ->
                    model.get().update(state, stack, resolver, display, level, owner, seed);
        });
    }

    private static ItemModel bake(ItemModel original, CuboidItemModelAccessor vanilla, BlockItem item,
                                  boolean procedural, SynapheiaManifest.Rule grout) {
        QuadCollection geometry;
        var properties = vanilla.erydon$properties();
        if (procedural) {
            var models = Minecraft.getInstance().getModelManager().getBlockStateModelSet();
            if (!(models.get(item.getBlock().defaultBlockState()) instanceof ErydonModel model)) return original;
            var family = ErydonSlopeModelClassifier.familyForId(BuiltInRegistries.ITEM.getKey(item));
            if (family != ErydonSlopeModelClassifier.Family.NONE) {
                properties = new ModelRenderProperties(properties.usesBlockLight(), properties.particleMaterial(),
                        ErydonSlopeItemTransforms.forFamily(family, properties.transforms()));
            }
            var preview = grout == null ? model : new SynapheiaGroutPreviewModel(model, grout);
            geometry = collect(preview, new ItemStack(item), Renderer.get(), ModelParts.spriteFinder());
        } else {
            var quads = vanilla.erydon$quads().all().stream().map(GeometryQuad::new).toList();
            // Modern arches use the complete native item parent. The placed anchor is empty.
            if (BuiltInRegistries.ITEM.getKey(item).getPath().endsWith("_arch_layer_modern")) {
                quads = quads.stream().map(q -> ArchLayerBakedModel.fit(q, net.minecraft.core.Direction.SOUTH, 1, true)).toList();
            }
            var builder = new QuadCollection.Builder();
            for (var quad : grout == null ? quads : SynapheiaGroutPreviewModel.withGrout(quads, grout)) {
                builder.addUnculledFace(quad.baked());
            }
            geometry = builder.build();
        }
        if (geometry.getAll().isEmpty()) return original;
        var fitted = InventoryIcon.fit(BuiltInRegistries.ITEM.getKey(item).getPath(), properties.transforms());
        if (fitted != properties.transforms()) {
            properties = new ModelRenderProperties(properties.usesBlockLight(), properties.particleMaterial(), fitted);
        }
        return CuboidItemModelAccessor.erydon$create(vanilla.erydon$tints(), geometry,
                properties, vanilla.erydon$transformation());
    }

    static QuadCollection collect(ErydonModel model, ItemStack stack, Renderer renderer, SpriteFinder sprites) {
        var builder = new QuadCollection.Builder();
        var emitter = renderer.quadEmitter(quad -> builder.addUnculledFace(quad.toBakedQuad(sprites.find(quad))));
        var context = new RenderContext.BlockEmission(emitter, null, BlockPos.ZERO, null,
                RandomSource.create(42L), side -> false);
        model.emitItemQuads(stack, context, context);
        return builder.build();
    }
}
