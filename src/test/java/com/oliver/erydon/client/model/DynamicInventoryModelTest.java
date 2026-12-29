package com.oliver.erydon.client.model;

import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadView;
import net.fabricmc.fabric.api.client.renderer.v1.sprite.SpriteFinder;
import net.fabricmc.fabric.impl.client.indigo.renderer.IndigoRenderer;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DynamicInventoryModelTest {
    @Test
    void emptySlopeAnchorSuppliesNativeItemQuadsThroughCtmWrapper() {
        try (var contents = MissingTextureAtlasSprite.create()) {
            var sprite = new TextureAtlasSprite(Identifier.fromNamespaceAndPath("erydon", "test_atlas"),
                    contents, 64, 64, 16, 16, 0) {};
            var finder = new SpriteFinder() {
                public TextureAtlasSprite find(QuadView view) { return sprite; }
                public TextureAtlasSprite find(float u, float v) { return sprite; }
            };
            var emptyAnchor = new ErydonModel() {
                public TextureAtlasSprite getParticleIcon() { return sprite; }
                public List<GeometryQuad> getQuads(BlockState state, Direction side, RandomSource random) {
                    return List.of();
                }
            };
            var preview = new ForwardingModel(new SlopeBakedModel(emptyAnchor)) {};
            var geometry = DynamicInventoryModel.collect(preview, null, IndigoRenderer.INSTANCE, finder);
            var quads = ItemQuads.split(geometry.getAll());
            assertFalse(quads.isEmpty());
            assertTrue(quads.all().size() >= 5);
            for (var quad : quads.all()) {
                assertSame(sprite, quad.materialInfo().sprite());
                for (int i = 0; i < 4; ++i) assertTrue(quad.position(i).isFinite());
            }
        }
    }
}
