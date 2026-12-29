package com.oliver.erydon.client.model;

import net.minecraft.server.packs.resources.ResourceMetadata;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.resources.Identifier;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class SynapheiaGroutPreviewModelTest {
    @Test
    void toolPreviewKeepsSlopeGeometryAndRotatedUvInBothSprites() {
        for (int width : new int[]{16, 32, 64}) {
            try (var stoneContents = contents("preview_stone", width);
                 var groutContents = contents("preview_grout", width)) {
                Identifier atlas = Identifier.fromNamespaceAndPath("erydon", "preview_atlas");
                TextureAtlasSprite stone = new TextureAtlasSprite(atlas, stoneContents, 512, 512, 64, 128, 0) { };
                TextureAtlasSprite grout = new TextureAtlasSprite(atlas, groutContents, 512, 512, 256, 320, 0) { };
                List<GeometryQuad> quads = new ArrayList<>();
                SynapheiaGroutPreviewModel.appendGrout(slope(stone), grout, quads);
                assertEquals(3, quads.size());
                double totalArea = 0;
                double jointArea = 0;
                for (GeometryQuad quad : quads) {
                    assertEquals(Direction.UP, quad.direction());
                    assertEquals(2, quad.getTintIndex());
                    assertFalse(quad.isShade());
                    for (int vertex = 0; vertex < 4; vertex++) {
                        float x = value(quad, vertex, 0), z = value(quad, vertex, 2);
                        assertEquals(x / 2, value(quad, vertex, 1), 0.000001);
                        assertEquals(quad.getSprite().getU(z), value(quad, vertex, 4), 0.000001);
                        assertEquals(quad.getSprite().getV((1 - x)), value(quad, vertex, 5), 0.000001);
                        assertEquals(0x00F000F0, quad.getVertices()[vertex * 8 + 6]);
                    }
                    double area = areaOnHorizontalPlane(quad);
                    totalArea += area;
                    if (quad.getSprite() == grout) jointArea += area;
                }
                double jointWidth = width == 64 ? 2.0 / 64 : 1.0 / 16;
                assertEquals(1, totalArea, 0.000001);
                assertEquals(2 * jointWidth - jointWidth * jointWidth, jointArea, 0.000001);
            }
        }
    }

    private static SpriteContents contents(String path, int width) {
        return new SpriteContents(Identifier.fromNamespaceAndPath("erydon", path), new FrameSize(width, width),
                new NativeImage(width, width, false));
    }

    private static GeometryQuad slope(TextureAtlasSprite sprite) {
        int[] data = new int[32];
        float[][] points = {{0, 0}, {0, 1}, {1, 1}, {1, 0}};
        for (int i = 0; i < points.length; i++) {
            float x = points[i][0], z = points[i][1];
            int move = i * 8;
            data[move] = Float.floatToIntBits(x);
            data[move + 1] = Float.floatToIntBits(x / 2);
            data[move + 2] = Float.floatToIntBits(z);
            data[move + 3] = -1;
            data[move + 4] = Float.floatToIntBits(sprite.getU(z));
            data[move + 5] = Float.floatToIntBits(sprite.getV((1 - x)));
            data[move + 6] = 0x00F000F0;
        }
        return new GeometryQuad(data, 2, Direction.UP, sprite, false);
    }

    private static float value(GeometryQuad quad, int vertex, int component) {
        return Float.intBitsToFloat(quad.getVertices()[vertex * 8 + component]);
    }

    private static double areaOnHorizontalPlane(GeometryQuad quad) {
        double twiceArea = 0;
        for (int i = 0; i < 4; i++) {
            int next = (i + 1) % 4;
            twiceArea += value(quad, i, 0) * value(quad, next, 2) - value(quad, next, 0) * value(quad, i, 2);
        }
        return Math.abs(twiceArea) / 2;
    }
}
