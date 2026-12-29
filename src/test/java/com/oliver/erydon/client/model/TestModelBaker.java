package com.oliver.erydon.client.model;

import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelDebugName;
import net.minecraft.client.resources.model.ResolvedModel;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.client.resources.model.cuboid.CuboidModel;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.client.resources.model.sprite.MaterialBaker;
import net.minecraft.resources.Identifier;
import org.joml.Vector3fc;

import java.io.Reader;
import java.io.StringReader;
import java.util.function.Function;

/** Headless model fixture. Minecraft resolves parent textures and bakes faces as in a reload. */
final class TestModelBaker implements ModelBaker, ModelBaker.Interner {
    private record Resolved(String debugName, UnbakedModel wrapped, ResolvedModel parent) implements ResolvedModel { }

    private final Function<Identifier, ResolvedModel> models;
    private final Function<Material, TextureAtlasSprite> sprites;
    private MaterialBaker materials;

    TestModelBaker(Function<Identifier, ResolvedModel> models, Function<Material, TextureAtlasSprite> sprites) {
        this.models = models;
        this.sprites = sprites;
    }

    static ArchitecturalModel read(String json) {
        return read(new StringReader(json));
    }

    static ArchitecturalModel read(Reader reader) {
        var resolved = new Resolved("fixture", CuboidModel.fromStream(reader), null);
        return ArchitecturalModel.resolve(new TestModelBaker(id -> resolved, null),
                Identifier.fromNamespaceAndPath("erydon", "block/fixture"));
    }

    static ArchitecturalModel resolve(Identifier id, Function<Identifier, CuboidModel> models) {
        var baker = new TestModelBaker(key -> resolveParent(key, models), null);
        return ArchitecturalModel.resolve(baker, id);
    }

    static ResolvedModel resolveParent(Identifier id, Function<Identifier, CuboidModel> models) {
        var model = models.apply(id);
        return new Resolved(id.toString(), model, model.parent() == null || !model.parent().getNamespace().equals("erydon")
                ? null : resolveParent(model.parent(), models));
    }

    static net.fabricmc.fabric.api.client.renderer.v1.mesh.Mesh drain(
            net.fabricmc.fabric.api.client.renderer.v1.mesh.MutableMesh builder) {
        var snapshot = builder.immutableCopy();
        builder.clear();
        return snapshot;
    }

    static RenderContext.BakedModelConsumer consumer(java.util.function.Consumer<ErydonModel> target) {
        return new RenderContext.BakedModelConsumer() {
            public void accept(ErydonModel model) { target.accept(model); }
            public void accept(ErydonModel model, net.minecraft.world.level.block.state.BlockState state) {
                target.accept(model);
            }
        };
    }

    @Override public ResolvedModel getModel(Identifier id) { return models.apply(id); }
    @Override public BlockStateModelPart missingBlockModelPart() { throw new AssertionError("Unexpected missing model"); }
    @Override public MaterialBaker materials() {
        if (materials != null) return materials;
        var empty = new net.minecraft.client.renderer.texture.SpriteLoader.Preparations(
                16, 16, 0, null, java.util.Map.of(), java.util.concurrent.CompletableFuture.completedFuture(null));
        materials = new MaterialBaker(empty, empty) {
            @Override public Material.Baked get(Material material, ModelDebugName owner) {
                return new Material.Baked(sprites.apply(material), false);
            }
        };
        return materials;
    }
    @Override public ModelBaker.Interner interner() { return this; }
    @Override public Vector3fc vector(Vector3fc vector) { return vector; }
    @Override public BakedQuad.MaterialInfo materialInfo(BakedQuad.MaterialInfo material) { return material; }
    @Override public <T> T compute(SharedOperationKey<T> key) { return key.compute(this); }
}
