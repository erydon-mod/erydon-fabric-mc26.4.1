package com.oliver.erydon.client.model;

import com.google.common.cache.CacheBuilder;
import com.google.common.cache.CacheLoader;
import com.google.common.cache.LoadingCache;
import com.oliver.erydon.Erydon;
import com.oliver.erydon.block.DiagonalWallBlock;
import com.oliver.erydon.block.GothicWallLayout;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelModifier;
import net.fabricmc.fabric.api.client.model.loading.v1.PreparableModelLoadingPlugin;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.item.ItemStack;
import net.minecraft.resources.Identifier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;


public final class GothicWallModel extends ForwardingModel {
    private static final Identifier MESH = Identifier.fromNamespaceAndPath(Erydon.MOD_ID, "meshes/gothic_wall.json");
    private static final Identifier PHASE = Identifier.fromNamespaceAndPath(Erydon.MOD_ID, "gothic_wall");
    private final GothicWallMesh mesh;
    private final Previews previews;

    GothicWallModel(ErydonModel wrapped, Previews previews) {
        this.wrapped = wrapped;
        this.previews = previews;
        this.mesh = previews.mesh;
    }

    public static void register() {
        PreparableModelLoadingPlugin.<GothicWallMesh>register((manager, executor) ->
                CompletableFuture.supplyAsync(() -> {
                    try (var source = manager.resourceManager().getResourceOrThrow(MESH).openAsReader()) {
                        return new GothicWallMesh(source);
                    } catch (IOException ex) {
                        throw new UncheckedIOException("Could not load " + MESH, ex);
                    }
                }, executor), (mesh, context) -> {
            var previews = new Previews(mesh);
            var wrappers = new ConcurrentHashMap<ErydonModel, GothicWallModel>();
            var bake = context.modifyBlockModelAfterBake();
            bake.addPhaseOrdering(ModelModifier.WRAP_LAST_PHASE, PHASE);
            bake.addPhaseOrdering(PHASE, SynapheiaModelLoadingPlugin.CTM_PHASE);
            bake.register(PHASE, (model, modification) -> {
                var id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(modification.state().getBlock());
                if (!id.getNamespace().equals(Erydon.MOD_ID) || !id.getPath().endsWith("_wall_gothic")) return model;
                return wrappers.computeIfAbsent(ErydonModel.of(model), key -> new GothicWallModel(key, previews));
            });
        });
    }

    @Override public boolean isVanillaAdapter() { return false; }

    @Override public List<GeometryQuad> getQuads(BlockState state, Direction face, RandomSource random) {
        if (face != null) return List.of();
        // Axiom and other positionless callers can supply the wall's connections
        // but have no world from which to infer a slope or a neighbouring pier.
        GothicWallLayout layout = state != null && state.getBlock() instanceof DiagonalWallBlock
                ? GothicWallLayout.resolve(EmptyBlockGetter.INSTANCE, state, BlockPos.ZERO) : null;
        return previews.get(getParticleIcon(), layout);
    }

    // One lazy, quad-count-bounded cache across all stone finishes per reload.
    // A key owns no world, renderer, wrapped model or prepared mesh section.
    static final class Previews {
        private record Key(TextureAtlasSprite sprite, GothicWallLayout layout) {}
        private final GothicWallMesh mesh;
        private final LoadingCache<Key, List<GeometryQuad>> quads;

        Previews(GothicWallMesh mesh) {
            this.mesh = mesh;
            quads = CacheBuilder.newBuilder().concurrencyLevel(1).maximumWeight(32_768)
                    .weigher((Key key, List<GeometryQuad> value) -> value.size())
                    .build(CacheLoader.from(this::bake));
        }

        List<GeometryQuad> get(TextureAtlasSprite sprite, GothicWallLayout layout) {
            return quads.getUnchecked(new Key(sprite, layout));
        }

        private List<GeometryQuad> bake(Key key) {
            var section = key.layout == null ? mesh.icon() : mesh.section(key.layout);
            var result = new ArrayList<GeometryQuad>(section.faces.length);
            for (int i = 0; i < section.faces.length; ++i) {
                Direction face = section.faces[i];
                int[] data = new int[32];
                for (int j = 0; j < 4; ++j) {
                    var p = section.vertices[3*i + Math.min(j, 2)];
                    int offset = j*8;
                    data[offset] = Float.floatToRawIntBits(p.x());
                    data[offset+1] = Float.floatToRawIntBits(p.y());
                    data[offset+2] = Float.floatToRawIntBits(p.z());
                    data[offset+3] = -1;
                    // Same projection and repeated third vertex as Section.emit.
                    float u = face.getAxis() == Direction.Axis.X ? p.z() : p.x();
                    float v = face.getAxis() == Direction.Axis.Y ? p.z() : 1-p.y();
                    data[offset+4] = Float.floatToRawIntBits(key.sprite.getU((.33f+.34f*u)));
                    data[offset+5] = Float.floatToRawIntBits(key.sprite.getV((.46f+.34f*v)));
                    data[offset+7] = (Math.round(127*p.nx()) & 255)
                            | ((Math.round(127*p.ny()) & 255) << 8)
                            | ((Math.round(127*p.nz()) & 255) << 16);
                }
                result.add(new GeometryQuad(data, -1, face, key.sprite, true));
            }
            return List.copyOf(result);
        }
    }

    @Override public void emitBlockQuads(BlockAndTintGetter view, BlockState state, BlockPos pos,
                                         Supplier<RandomSource> random, RenderContext context) {
        mesh.section(GothicWallLayout.resolve(view,state,pos)).emit(context.getEmitter(),getParticleIcon());
    }

    @Override public void emitItemQuads(ItemStack stack, Supplier<RandomSource> random, RenderContext context) {
        mesh.icon().emit(context.getEmitter(), getParticleIcon());
    }
}
