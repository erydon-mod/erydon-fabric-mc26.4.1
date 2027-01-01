package com.oliver.erydon.client.model;

import net.fabricmc.fabric.api.client.model.loading.v1.ExtraModelKey;
import net.fabricmc.fabric.api.client.model.loading.v1.FabricModelManager;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.UnbakedExtraModel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.dispatch.SingleVariant;
import net.minecraft.client.renderer.block.dispatch.Variant;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ResolvableModel;
import net.minecraft.resources.Identifier;
import java.util.WeakHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/** Bake each auxiliary block part once per resource reload. The manager owns the baked models. */
final class ModelParts {
    private static final Map<Identifier, ExtraModelKey<ErydonModel>> KEYS = new java.util.concurrent.ConcurrentHashMap<>();

    interface Modifier {
        ErydonModel bake(Identifier id, ErydonModel original, ModelBaker baker);
    }
    // A carved part can be supplied entirely by the mesh library. Asking the
    // vanilla resolver for a JSON model in that case reports a missing model.
    private record VirtualParts(CarvedStoneModels models) implements Modifier {
        @Override public ErydonModel bake(Identifier id, ErydonModel original, ModelBaker baker) {
            var part = models.resolve(id);
            return part == null ? original : part.bake(baker);
        }
    }

    static void addCarvedParts(ModelLoadingPlugin.Context context, CarvedStoneModels models) {
        modify(context, new VirtualParts(models));
    }

    private static final Map<ModelLoadingPlugin.Context, List<Modifier>> MODIFIERS = new WeakHashMap<>();
    static synchronized List<Modifier> modifiers(ModelLoadingPlugin.Context context) {
        return MODIFIERS.computeIfAbsent(context, unused -> new java.util.ArrayList<>());
    }
    static void modify(ModelLoadingPlugin.Context context, Modifier modifier) {
        modifiers(context).add(modifier);
    }

    static void register(ModelLoadingPlugin.Context context, Supplier<List<Identifier>> models) {
        var pipeline = modifiers(context);
        for (Identifier id : new java.util.LinkedHashSet<>(models.get())) {
            var key = KEYS.computeIfAbsent(id, k -> ExtraModelKey.create(k::toString));
            context.addModel(key, new UnbakedExtraModel<>() {
                private ErydonRawModelLoadingPlugin.RawUnbakedModel virtual;

                @Override public void resolveDependencies(ResolvableModel.Resolver resolver) {
                    for (var modifier : pipeline) {
                        if (modifier instanceof VirtualParts parts) {
                            virtual = parts.models.resolve(id);
                            if (virtual != null) return;
                        }
                    }
                    resolver.markDependency(id);
                }
                @Override public ErydonModel bake(ModelBaker baker) {
                    ErydonModel result = virtual == null
                            ? ErydonModel.of(new SingleVariant(new Variant(id).bake(baker)))
                            : virtual.bake(baker);
                    for (Modifier modifier : pipeline) {
                        if (!(modifier instanceof VirtualParts)) result = modifier.bake(id, result, baker);
                    }
                    return result;
                }
            });
        }
    }

    static ErydonModel get(Identifier id) {
        var key = KEYS.get(id);
        return key == null ? null : ((FabricModelManager) Minecraft.getInstance().getModelManager()).getModel(key);
    }

    static net.fabricmc.fabric.api.client.renderer.v1.sprite.SpriteFinder spriteFinder() {
        var atlas = Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(net.minecraft.data.AtlasIds.BLOCKS);
        return ((net.fabricmc.fabric.api.client.renderer.v1.sprite.FabricTextureAtlas) atlas).spriteFinder();
    }

    static boolean opaque(net.minecraft.world.level.block.state.BlockState state) {
        var material = Minecraft.getInstance().getModelManager().getBlockStateModelSet().getParticleMaterial(state);
        return !material.forceTranslucent() && material.sprite().transparency().isOpaque();
    }

    static float localU(TextureAtlasSprite sprite, float u) { return (u - sprite.getU0()) / (sprite.getU1() - sprite.getU0()); }
    static float localV(TextureAtlasSprite sprite, float v) { return (v - sprite.getV0()) / (sprite.getV1() - sprite.getV0()); }
    static float shrink(TextureAtlasSprite sprite) {
        return 4.0F * Math.min((sprite.getU1() - sprite.getU0()) / sprite.contents().width(),
                (sprite.getV1() - sprite.getV0()) / sprite.contents().height());
    }
}
