package com.oliver.erydon.client.model;

import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.block.dispatch.SingleVariant;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class NativeModelCacheTest {
    private static final class CountingPart implements BlockStateModelPart {
        int calls;
        public List<BakedQuad> getQuads(Direction side) { calls++; return List.of(); }
        public boolean useAmbientOcclusion() { return true; }
        public Material.Baked particleMaterial() { throw new AssertionError("Unexpected particle lookup"); }
        public int materialFlags() { return 0; }
    }

    @Test void staticFacesAreConvertedOncePerReload() {
        var part = new CountingPart();
        var model = new SingleVariant(part);
        var random = RandomSource.create(17);
        for (int reload = 1; reload <= 2; reload++) {
            var adapter = ErydonModel.of(model);
            for (int i = 0; i < 100; i++) {
                adapter.getQuads(null, null, random);
                for (var face : Direction.values()) adapter.getQuads(null, face, random);
            }
            assertEquals(7 * reload, part.calls);
        }
        assertEquals(RandomSource.create(17).nextInt(), random.nextInt());
    }

    @Test void dynamicPartsAreSelectedOnEveryCall() {
        var first = new CountingPart();
        var second = new CountingPart();
        var adapter = ErydonModel.of(new BlockStateModel() {
            private int calls;
            public void collectParts(RandomSource random, List<BlockStateModelPart> output) {
                output.add(calls++ % 2 == 0 ? first : second);
            }
            public Material.Baked particleMaterial() { throw new AssertionError("Unexpected particle lookup"); }
            public int materialFlags() { return 0; }
        });
        var random = RandomSource.create(17);
        for (int i = 0; i < 10; i++) adapter.getQuads(null, Direction.NORTH, random);
        assertEquals(5, first.calls);
        assertEquals(5, second.calls);
    }
}
