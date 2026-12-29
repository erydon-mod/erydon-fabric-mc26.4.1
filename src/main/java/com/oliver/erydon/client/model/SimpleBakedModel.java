package com.oliver.erydon.client.model;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.cuboid.ItemTransforms;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import java.util.List;
import java.util.Map;

/** Immutable pre-split faces produced by the architectural mesh bakers. */
record SimpleBakedModel(List<GeometryQuad> general, Map<Direction, List<GeometryQuad>> sides,
                        boolean useAmbientOcclusion, boolean isGui3d, boolean usesBlockLight,
                        TextureAtlasSprite getParticleIcon, ItemTransforms getTransform, ItemOverrides getOverrides)
        implements ErydonModel {
    @Override public List<GeometryQuad> getQuads(BlockState state, Direction face, RandomSource random) {
        return face == null ? general : sides.getOrDefault(face, List.of());
    }
}
