package com.oliver.erydon.client.model;

import com.oliver.erydon.block.CorniceAssembly;
import com.oliver.erydon.client.pom.CornicePartMaterialTransport;
import net.fabricmc.fabric.api.blockgetter.v2.FabricBlockGetter;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.MutableQuadView;
import net.fabricmc.fabric.api.util.TriState;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.lighting.LevelLightEngine;

import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.BooleanSupplier;

/** Each saved part retains its own baked model, CTM rules, textures and shader identity. */
public final class CorniceAssemblyBakedModel extends ForwardingModel {
    private final Function<BlockState, ErydonModel> models;
    private final BooleanSupplier globalAo;

    public CorniceAssemblyBakedModel(ErydonModel wrapped) {
        this(wrapped, state -> ErydonModel.of(Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(state)));
    }

    CorniceAssemblyBakedModel(ErydonModel wrapped, Function<BlockState, ErydonModel> models) {
        this(wrapped, models, () -> Minecraft.getInstance().options.ambientOcclusion().get());
    }

    CorniceAssemblyBakedModel(ErydonModel wrapped, Function<BlockState, ErydonModel> models, BooleanSupplier globalAo) {
        this.wrapped = wrapped;
        this.models = models;
        this.globalAo = globalAo;
    }

    @Override public boolean isVanillaAdapter() { return false; }
    @Override public boolean useAmbientOcclusion() { return true; }

    @Override
    public void emitBlockQuads(BlockAndTintGetter view, BlockState state, BlockPos pos,
                               Supplier<RandomSource> getRandom, RenderContext context) {
        CorniceAssembly.Contents contents = CorniceAssembly.contents(view, pos);
        boolean ambientOcclusion = globalAo.getAsBoolean();
        for (BlockState cornice : contents.cornices()) emitPart(view, cornice, pos, getRandom, context, ambientOcclusion);
        if (contents.cover() != null) emitPart(view, contents.cover(), pos, getRandom, context, ambientOcclusion);
    }

    private void emitPart(BlockAndTintGetter view, BlockState part, BlockPos pos,
                          Supplier<RandomSource> getRandom, RenderContext context, boolean globalAo) {
        ErydonModel model = models.apply(part);
        if (model == null || model == this) return;
        PartView partView = new PartView(view, pos.immutable(), part);
        // A lit cover changes the carrier's luminance. Explicit per-part AO
        // prevents that from disabling ambient occlusion on an unlit cornice.
        PartAo transform = new PartAo(globalAo, model.useAmbientOcclusion() && part.getLightEmission() == 0);
        boolean materialTransport = CornicePartMaterialTransport.supportsContext(context);
        BlockState previous = materialTransport ? CornicePartMaterialTransport.push(part) : null;
        context.pushTransform(transform);
        try {
            model.emitBlockQuads(partView, part, pos, getRandom, new PartContext(context, part));
        } finally {
            context.popTransform();
            if (materialTransport) CornicePartMaterialTransport.restore(previous);
        }
    }

    /** State-only previews cannot infer saved parts; the internal carrier has an authored empty fallback. */
    @Override public List<GeometryQuad> getQuads(BlockState state, Direction face, RandomSource getRandom) { return List.of(); }

    /** Vanilla multipart fallbacks must select with the original part state, not the carrier state. */
    @SuppressWarnings("removal")
    private record PartContext(RenderContext source, BlockState part)
            implements RenderContext, CornicePartMaterialTransport.SourceContext {
        @Override public RenderContext originalContext() { return source; }
        @Override public net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter getEmitter() { return source.getEmitter(); }
        @Override public boolean hasTransform() { return source.hasTransform(); }
        @Override public void pushTransform(QuadTransform transform) { source.pushTransform(transform); }
        @Override public void popTransform() { source.popTransform(); }
        @Override public boolean isFaceCulled(Direction face) { return false; }
        @Override public BakedModelConsumer bakedModelConsumer() {
            return new BakedModelConsumer() {
                @Override public void accept(ErydonModel model) { source.bakedModelConsumer().accept(model, part); }
                @Override public void accept(ErydonModel model, BlockState explicit) { source.bakedModelConsumer().accept(model, explicit); }
            };
        }
    }

    private static final class PartAo implements RenderContext.QuadTransform {
        private final TriState ao;
        private final boolean globalAo;

        private PartAo(boolean globalAo, boolean ambientOcclusion) {
            this.globalAo = globalAo;
            ao = globalAo && ambientOcclusion ? TriState.TRUE : TriState.FALSE;
        }

        @Override public boolean transform(MutableQuadView quad) {
            if (!globalAo || quad.ambientOcclusion() == TriState.DEFAULT) quad.ambientOcclusion(ao);
            return true;
        }
    }

    /** Only the current model sees its original state; saved assembly attachments remain available to join discovery. */
    private record PartView(BlockAndTintGetter delegate, BlockPos owner, BlockState part) implements BlockAndTintGetter, FabricBlockGetter {
        @Override public BlockState getBlockState(BlockPos pos) { return owner.equals(pos) ? part : delegate.getBlockState(pos); }
        // Keep the carrier's immutable attachment when a child model queries the shared cell.
        @Override public Object getBlockEntityRenderData(BlockPos pos) {
            return delegate instanceof FabricBlockGetter attached ? attached.getBlockEntityRenderData(pos) : null;
        }
        @Override public BlockEntity getBlockEntity(BlockPos pos) { return delegate.getBlockEntity(pos); }
        @Override public FluidState getFluidState(BlockPos pos) { return delegate.getFluidState(pos); }
        @Override public net.minecraft.world.level.CardinalLighting cardinalLighting() { return delegate.cardinalLighting(); }
        @Override public LevelLightEngine getLightEngine() { return delegate.getLightEngine(); }
        @Override public int getBlockTint(BlockPos pos, ColorResolver resolver) { return delegate.getBlockTint(pos, resolver); }
        @Override public int getHeight() { return delegate.getHeight(); }
        @Override public int getMinY() { return delegate.getMinY(); }
    }
}
