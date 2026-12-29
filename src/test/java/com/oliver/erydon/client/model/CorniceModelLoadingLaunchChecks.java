package com.oliver.erydon.client.model;

import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelModifier;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

/** Exercises the registered family loader's actual factories and reload-scoped cache. */
public final class CorniceModelLoadingLaunchChecks {
    private CorniceModelLoadingLaunchChecks() { }

    public static void run() throws Exception {
        var loader = new ErydonFamilyModelLoadingPlugin();
        CapturedLoad first = load(loader);
        ErydonModel source = (ErydonModel) Proxy.newProxyInstance(ErydonModel.class.getClassLoader(),
                new Class<?>[]{ErydonModel.class}, (proxy, method, args) -> {
                    if (method.getName().equals("getParticleIcon")) return null;
                    throw new AssertionError("Unexpected dummy model access " + method.getName());
                });
        var field = CorniceBakedModel.class.getDeclaredField("fittedQuads");
        field.setAccessible(true);
        CorniceFittedCache shared = null;
        ErydonModel firstPath = null;
        int wrappers = 0;
        for (String path : new String[]{"glacium_cornice_modern", "glacium_cornice_georgian"}) {
            Identifier block = Identifier.fromNamespaceAndPath("erydon", path);
            require(BuiltInRegistries.BLOCK.containsKey(block), "Live loader test needs registered cornice " + block);
            for (String suffix : CorniceBakedModel.modelSuffixes(path)) {
                require(first.models.contains(CorniceBakedModel.modelId(path, suffix)),
                        "Registered family loader omitted a cornice child model");
            }
            ErydonModel placed = modify(first, source, new BlockModelId(block,
                    "facing=north,shape=diagonal_primary"));
            require(placed instanceof CorniceBakedModel, "Live family loader did not create a cornice wrapper");
            CorniceFittedCache cache = cache(field, placed);
            if (shared == null) shared = cache;
            require(cache == shared, "Live cornice materials allocated separate fitted caches");
            ErydonModel otherPose = modify(first, source, new BlockModelId(block,
                    "facing=east,shape=broad_right_secondary"));
            require(otherPose == placed, "Live cornice poses did not reuse their block wrapper");
            ErydonModel halfPose = modify(first, source, new BlockModelId(block, "facing=west,shape=half_edge_low"));
            require(halfPose == placed, "An appended half-support pose lost its actual family wrapper/model chain");
            ErydonModel defaultPose = modify(first, source, new BlockModelId(block, ""));
            require(defaultPose instanceof CorniceBakedModel && cache(field, defaultPose) == shared,
                    "Default cornice allocated another fitted geometry budget");
            if (firstPath == null) firstPath = placed;
            else require(firstPath != placed, "Two materials incorrectly shared one material-specific model");
            wrappers += 4;
        }
        require(modify(first, source, new BlockModelId(Identifier.fromNamespaceAndPath("minecraft", "stone"), "")) == source,
                "Cornice factory changed a foreign model");
        CapturedLoad second = load(loader);
        ErydonModel reloaded = modify(second, source, new BlockModelId(Identifier.fromNamespaceAndPath("erydon", "glacium_cornice_modern"),
                "facing=north,shape=diagonal_primary"));
        require(reloaded instanceof CorniceBakedModel && cache(field, reloaded) != shared,
                "Resource reload retained the previous atlas's fitted cache");
        resolvedProfileVolumeContexts(loader, source);
        System.out.println("ERYDON_CORNICE_LIVE_MODEL_CACHE_OK: " + wrappers
                + " actual family-loader material/pose/default-state factories share one cache; next reload creates a fresh budget");
    }

    private static void resolvedProfileVolumeContexts(ErydonFamilyModelLoadingPlugin loader, ErydonModel wrapped) throws Exception {
        var json = TestModelBaker.read("""
                {"textures":{"stone":"erydon:custom_crop_material"},"elements":[
                  {"from":[2,5,1],"to":[14,15,4],"faces":{"west":{"texture":"#stone"}}}]}
                """);
        var volumeField = CorniceBakedModel.class.getDeclaredField("profileVolumes"); volumeField.setAccessible(true);
        try (var firstContents = new net.minecraft.client.renderer.texture.SpriteContents(Identifier.fromNamespaceAndPath("erydon","profile_reload_a"),
                new net.minecraft.client.resources.metadata.animation.FrameSize(16,16),new com.mojang.blaze3d.platform.NativeImage(16,16,false));
             var secondContents = new net.minecraft.client.renderer.texture.SpriteContents(Identifier.fromNamespaceAndPath("erydon","profile_reload_b"),
                new net.minecraft.client.resources.metadata.animation.FrameSize(16,16),new com.mojang.blaze3d.platform.NativeImage(16,16,false))) {
            var firstSprite = new ProfileSprite(firstContents); var secondSprite = new ProfileSprite(secondContents);
            int[] reads = {0};
            net.minecraft.client.resources.model.ModelBaker baker = (net.minecraft.client.resources.model.ModelBaker) Proxy.newProxyInstance(
                    net.minecraft.client.resources.model.ModelBaker.class.getClassLoader(),new Class<?>[]{net.minecraft.client.resources.model.ModelBaker.class},
                    (proxy,method,args) -> {
                        if (method.getName().equals("getModel")) {
                            require(args[0].equals(CorniceBakedModel.modelId("glacium_cornice_georgian","straight")),
                                    "Cornice profile volume resolved a rotated/icon/foreign source"); reads[0]++; return json.resolved();
                        }
                        throw new AssertionError("Unexpected profile Baker access " + method.getName());
                    });
            Identifier block = Identifier.fromNamespaceAndPath("erydon","glacium_cornice_georgian");
            CapturedLoad first = load(loader);
            ErydonModel model = modify(first,wrapped,new BlockModelId(block,"facing=north,shape=half_edge_low"),baker,ignored -> firstSprite);
            @SuppressWarnings("unchecked") List<com.oliver.erydon.client.model.GeometryQuad> volumes =
                    (List<com.oliver.erydon.client.model.GeometryQuad>) volumeField.get(model);
            require(volumes != null && volumes.size() == 6,"Resolved custom JSON did not supply all six actual element-volume faces");
            double low = 1, high = 0;
            for (var quad : volumes) {
                require(quad.getSprite() == firstSprite,"Profile cap ignored the actual resolved texture getter");
                for (int vertex = 0; vertex < 4; vertex++) {
                    double x = Float.intBitsToFloat(quad.getVertices()[vertex * 8]); low = Math.min(low,x); high = Math.max(high,x);
                }
            }
            require(Math.abs(low-.125) < .000001 && Math.abs(high-.875) < .000001,
                    "Profile cap used a native classpath model instead of the actual JSON override");
            require(modify(first,wrapped,new BlockModelId(block,"facing=west,shape=half_edge_high"),baker,ignored -> firstSprite) == model
                            && reads[0] == 1,"Profile geometry was rebaked for another saved pose");
            ErydonModel reloaded = modify(load(loader),wrapped,new BlockModelId(block,"facing=north,shape=half_edge_low"),baker,ignored -> secondSprite);
            @SuppressWarnings("unchecked") List<com.oliver.erydon.client.model.GeometryQuad> fresh =
                    (List<com.oliver.erydon.client.model.GeometryQuad>) volumeField.get(reloaded);
            require(fresh != volumes && fresh.stream().allMatch(q -> q.getSprite() == secondSprite) && reads[0] == 2,
                    "Resource reload retained previous profile-volume/material metadata");
            var custom = (net.minecraft.client.resources.model.ResolvedModel) Proxy.newProxyInstance(
                    net.minecraft.client.resources.model.ResolvedModel.class.getClassLoader(),new Class<?>[]{net.minecraft.client.resources.model.ResolvedModel.class},
                    (proxy,method,args) -> { if (method.getName().equals("getTopGeometry")) return null; throw new AssertionError("Custom loader volume must remain opaque"); });
            var customBaker = (net.minecraft.client.resources.model.ModelBaker) Proxy.newProxyInstance(
                    net.minecraft.client.resources.model.ModelBaker.class.getClassLoader(),new Class<?>[]{net.minecraft.client.resources.model.ModelBaker.class},
                    (proxy,method,args) -> { if(method.getName().equals("getModel"))return custom;throw new AssertionError(method.getName()); });
            require(volumeField.get(modify(load(loader),wrapped,new BlockModelId(block,"facing=north,shape=half_edge_low"),
                            customBaker,ignored -> firstSprite)) == null,"A custom non-JSON model acquired invented native volume metadata");
        }
    }

    private static final class ProfileSprite extends net.minecraft.client.renderer.texture.TextureAtlasSprite {
        ProfileSprite(net.minecraft.client.renderer.texture.SpriteContents contents) { super(Identifier.fromNamespaceAndPath("erydon","profile_atlas"),contents,64,64,16,32, 0); }
    }

    private record CapturedLoad(Event<ModelModifier.AfterBakeBlock> event, List<Identifier> models) { }

    private static CapturedLoad load(ErydonFamilyModelLoadingPlugin loader) {
        Event<ModelModifier.AfterBakeBlock> event = EventFactory.createArrayBacked(ModelModifier.AfterBakeBlock.class,
                callbacks -> (model, context) -> {
                    for (ModelModifier.AfterBakeBlock callback : callbacks) model = callback.modifyModelAfterBake(model, context);
                    return model;
                });
        List<Identifier> models = new ArrayList<>();
        ModelLoadingPlugin.Context context = (ModelLoadingPlugin.Context) Proxy.newProxyInstance(
                ModelLoadingPlugin.Context.class.getClassLoader(), new Class<?>[]{ModelLoadingPlugin.Context.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "modifyBlockModelAfterBake" -> event;
                    case "addModel" -> {
                        ((net.fabricmc.fabric.api.client.model.loading.v1.UnbakedExtraModel<?>) args[1])
                                .resolveDependencies(models::add);
                        yield null;
                    }
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> throw new AssertionError("Unexpected loader context access " + method.getName());
                });
        loader.initialize(context);
        return new CapturedLoad(event, List.copyOf(models));
    }

    private static ErydonModel modify(CapturedLoad load, ErydonModel model, BlockModelId id) {
        return modify(load, model, id, null, null);
    }

    private static ErydonModel modify(CapturedLoad load, ErydonModel model, BlockModelId id,
                                     net.minecraft.client.resources.model.ModelBaker baker,
                                     java.util.function.Function<net.minecraft.client.resources.model.sprite.Material, net.minecraft.client.renderer.texture.TextureAtlasSprite> textures) {
        var block = BuiltInRegistries.BLOCK.getValue(id.id());
        var state = block.getStateDefinition().getPossibleStates().stream().filter(candidate -> {
            if (id.variant().isEmpty()) return true;
            var description = candidate.toString();
            return java.util.Arrays.stream(id.variant().split(",")).allMatch(description::contains);
        }).findFirst().orElseThrow(() -> new AssertionError("Missing probe pose " + id));
        var fixture = baker == null ? null : new TestModelBaker(baker::getModel, textures);
        ModelModifier.AfterBakeBlock.Context context = (ModelModifier.AfterBakeBlock.Context) Proxy.newProxyInstance(
                ModelModifier.AfterBakeBlock.Context.class.getClassLoader(), new Class<?>[]{ModelModifier.AfterBakeBlock.Context.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("state")) return state;
                    if (method.getName().equals("baker")) return fixture;
                    throw new AssertionError("Unexpected bake context access " + method.getName());
                });
        return ErydonModel.of(load.event.invoker().modifyModelAfterBake(model, context));
    }

    private static CorniceFittedCache cache(Field field, ErydonModel model) throws IllegalAccessException {
        return (CorniceFittedCache) field.get(model);
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
