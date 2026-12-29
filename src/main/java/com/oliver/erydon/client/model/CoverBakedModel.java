package com.oliver.erydon.client.model;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.client.resources.model.cuboid.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.client.renderer.block.BlockAndTintGetter;

import java.util.List;
import java.util.function.Supplier;

public final class CoverBakedModel implements ErydonModel {

    private final ErydonModel wrapped;
    private final TextureAtlasSprite particle;

    public CoverBakedModel(ErydonModel wrapped) {
        this.wrapped = wrapped;
        this.particle = wrapped.getParticleIcon();
    }

    @Override
    public boolean isVanillaAdapter() {
        return false;
    }

    @Override
    @SuppressWarnings("removal")
    public void emitBlockQuads(BlockAndTintGetter view,
                               BlockState state,
                               BlockPos pos,
                               Supplier<RandomSource> randomSupplier,
                               RenderContext context) {
        // keep vanilla geometry, but via ErydonModel path
        context.fallbackConsumer().accept(wrapped);
    }

    @Override
    @SuppressWarnings("removal")
    public void emitItemQuads(ItemStack stack, Supplier<RandomSource> randomSupplier, RenderContext context) {
        context.fallbackConsumer().accept(wrapped);
    }

    @Override
    public List<GeometryQuad> getQuads(BlockState state, Direction face, RandomSource getRandom) {
        return wrapped.getQuads(state, face, getRandom);
    }

    @Override
    public boolean useAmbientOcclusion() {
        return true; // THIS is the key part for the smooth lighting
    }

    @Override
    public boolean isGui3d() {
        return wrapped.isGui3d();
    }

    @Override
    public boolean usesBlockLight() {
        return wrapped.usesBlockLight();
    }

    @Override
    public boolean isCustomRenderer() {
        return wrapped.isCustomRenderer();
    }

    @Override
    public TextureAtlasSprite getParticleIcon() {
        return particle;
    }

    @Override
    public ItemTransforms getTransform() {
        return wrapped.getTransform();
    }

    @Override
    public ItemOverrides getOverrides() {
        return wrapped.getOverrides();
    }
}
