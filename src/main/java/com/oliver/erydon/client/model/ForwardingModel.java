package com.oliver.erydon.client.model;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import java.util.List;

public abstract class ForwardingModel implements ErydonModel {
    protected ErydonModel wrapped;
    protected ForwardingModel() {}
    protected ForwardingModel(ErydonModel wrapped) { this.wrapped = wrapped; }
    public ErydonModel getWrappedModel() { return wrapped; }
    @Override public List<GeometryQuad> getQuads(BlockState state, Direction side, RandomSource random) {
        return wrapped.getQuads(state, side, random);
    }
    @Override public void emitItemQuads(net.minecraft.world.item.ItemStack stack,
                                        java.util.function.Supplier<RandomSource> random, RenderContext context) {
        wrapped.emitItemQuads(stack, random, context);
    }
    @Override public boolean useAmbientOcclusion() { return wrapped.useAmbientOcclusion(); }
    @Override public boolean isGui3d() { return wrapped.isGui3d(); }
    @Override public boolean usesBlockLight() { return wrapped.usesBlockLight(); }
    @Override public boolean isCustomRenderer() { return wrapped.isCustomRenderer(); }
    @Override public ItemOverrides getOverrides() { return wrapped.getOverrides(); }
    @Override public net.minecraft.client.resources.model.cuboid.ItemTransforms getTransform() { return wrapped.getTransform(); }
    @Override public TextureAtlasSprite getParticleIcon() { return wrapped.getParticleIcon(); }
}
