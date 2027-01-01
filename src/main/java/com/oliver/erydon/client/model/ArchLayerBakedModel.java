package com.oliver.erydon.client.model;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.oliver.erydon.block.ArchLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import org.joml.Vector3f;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;


/** Fit the complete source arch before Synapheia chooses and splits its world texture cells. */
final class ArchLayerBakedModel extends ForwardingModel {
    private final Geometry geometry;
    private final String itemSource;
    private volatile List<GeometryQuad> icon;

    ArchLayerBakedModel(ErydonModel wrapped, Geometry geometry, String itemSource) {
        this.wrapped = wrapped;
        this.geometry = geometry;
        this.itemSource = itemSource;
    }

    @Override public boolean isVanillaAdapter() { return false; }

    @Override public void emitBlockQuads(BlockAndTintGetter view, BlockState state, BlockPos pos,
                                         Supplier<RandomSource> random, RenderContext context) {
        if (!(state.getBlock() instanceof ArchLayerBlock block)) return;
        var source = block.sourceState(state, view, pos);
        emit(geometry.section(source, state.getValue(BlockStateProperties.LAYERS)), context);
    }

    @Override public void emitItemQuads(ItemStack stack, Supplier<RandomSource> random, RenderContext context) {
        emit(icon(), context);
    }

    private static void emit(List<GeometryQuad> quads, RenderContext context) {
        if (quads.isEmpty()) return;
        var emitter = context.getEmitter();
        // Every source bucket is already included once. An inset front is never a cull boundary.
        for (var quad : quads) emitter.fromBakedQuad(quad.baked()).cullFace(null).emit();
    }

    @Override public List<GeometryQuad> getQuads(BlockState state, Direction face, RandomSource random) {
        if (face != null) return List.of();
        if (state == null) return icon();
        // Positionless previews have no attached cell. Show the actual single-piece arch.
        if (state == null || !(state.getBlock() instanceof ArchLayerBlock layer)) return List.of();
        return geometry.section(layer.sourceState(state, ArchLayerBlock.Cell.SINGLE), state.getValue(BlockStateProperties.LAYERS));
    }

    private List<GeometryQuad> icon() {
        var found = icon;
        if (found != null) return found;
        if (itemSource == null) return List.of();
        ErydonModel model = wrapped;
        if (!itemSource.endsWith("_arch_modern")) {
            var id = itemSource.endsWith("_arch_georgian") ? ArchGeorgianBakedModel.modelId(itemSource, "icon")
                    : ArchRomanesqueBakedModel.modelId(itemSource, "icon");
            model = ModelParts.get(id);
        }
        var source = AxiomFallbackQuads.collect(model, null, RandomSource.create(0));
        var fitted = new ArrayList<GeometryQuad>(source.size());
        for (var quad : source) fitted.add(fit(quad, Direction.SOUTH, 1, true));
        return icon = List.copyOf(fitted);
    }

    /** Reload-scoped budget shared by all finishes. The source wrapper assembles its own children. */
    static final class Geometry {
        private record Key(BlockState source, int layers) {}
        private final Cache<Key, List<GeometryQuad>> cache = CacheBuilder.newBuilder()
                .maximumWeight(65536).weigher((Key key, List<GeometryQuad> quads) -> 1 + quads.size()).build();

        List<GeometryQuad> section(BlockState source, int layers) {
            var key = new Key(source, layers);
            var found = cache.getIfPresent(key);
            if (found != null) return found;
            var model = ErydonModel.of(Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(source));
            // All four full-depth wrappers provide the complete stream on the null face.
            var quads = model.getQuads(source, null, RandomSource.create(0));
            var fitted = new ArrayList<GeometryQuad>(quads.size());
            var front = source.getValue(BlockStateProperties.HORIZONTAL_FACING);
            for (var quad : quads) fitted.add(fit(quad, front, layers, false));
            var result = List.copyOf(fitted);
            cache.put(key, result);
            return result;
        }
    }

    static GeometryQuad fit(GeometryQuad quad, Direction front, int layers, boolean icon) {
        if (layers == 8) return quad;
        int[] data = quad.getVertices().clone();
        int axis = front.getAxis() == Direction.Axis.X ? 0 : 2;
        double scale = layers / 8.0;
        for (int i = 0; i < 32; i += 8) {
            double value = Float.intBitsToFloat(data[i + axis]);
            double depth = icon ? .5 + (value - .5) * scale : ArchLayerBlock.depth(front, layers, value);
            data[i + axis] = Float.floatToRawIntBits((float) depth);
            data[i + 7] = WideArchQuads.normal(data[i + 7], axis == 0 ? scale : 1, 1, axis == 2 ? scale : 1);
        }
        var normal = diagonal(data, 0, 16).cross(diagonal(data, 8, 24));
        var face = normal.lengthSquared() == 0 ? quad.direction() : Direction.getApproximateNearest(normal.x, normal.y, normal.z);
        if (!icon) WideArchQuads.projectCellUvs(data, quad, face);
        return new GeometryQuad(data, quad.getTintIndex(), face, quad.getSprite(), quad.isShade());
    }

    private static Vector3f diagonal(int[] data, int a, int b) {
        return new Vector3f(Float.intBitsToFloat(data[b]) - Float.intBitsToFloat(data[a]),
                Float.intBitsToFloat(data[b + 1]) - Float.intBitsToFloat(data[a + 1]),
                Float.intBitsToFloat(data[b + 2]) - Float.intBitsToFloat(data[a + 2]));
    }
}
