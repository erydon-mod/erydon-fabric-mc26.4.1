package com.oliver.erydon.client.model;

import net.minecraft.server.packs.resources.ResourceMetadata;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.resources.Identifier;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

class ArchHorizontalReflectionTest {
    @Test
    void authoredDepthMirrorKeepsWorldUvPhaseInsideTheOriginalSprite() {
        try (var contents = new SpriteContents(Identifier.fromNamespaceAndPath("erydon", "arch_mirror_fixture"),
                new FrameSize(16, 16), new NativeImage(16, 16, false))) {
            TextureAtlasSprite sprite = new TextureAtlasSprite(Identifier.fromNamespaceAndPath("erydon", "fixture_atlas"), contents, 64, 64, 16, 32, 0) { };
            for (Direction facing : new Direction[]{Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST}) {
                var mirror = ArchHorizontalReflection.forDepthMirror(facing);
                for (Direction face : Direction.values()) {
                    int[] data = new int[32];
                    for (int vertex = 0; vertex < 4; vertex++) {
                        int move = vertex * 8;
                        data[move] = Float.floatToRawIntBits(.125F + vertex * .125F);
                        data[move + 1] = Float.floatToRawIntBits(.25F);
                        data[move + 2] = Float.floatToRawIntBits(.25F + vertex * .125F);
                        data[move + 4] = Float.floatToRawIntBits(sprite.getU((2 + vertex * 2) / 16.0F));
                        data[move + 5] = Float.floatToRawIntBits(sprite.getV((4 + vertex * 2) / 16.0F));
                        data[move + 7] = (face.getStepX() * 127 & 255)
                                | ((face.getStepY() * 127 & 255) << 8) | ((face.getStepZ() * 127 & 255) << 16);
                    }
                    GeometryQuad original = new GeometryQuad(data, -1, face, sprite, true);
                    GeometryQuad reflected = mirror.reflect(original);
                    boolean flipU = face.getAxis() != Direction.Axis.Y || facing.getAxis() == Direction.Axis.X;
                    assertEquals(sprite.getU((flipU ? 14 : 2) / 16.0F),
                            Float.intBitsToFloat(reflected.getVertices()[4]), .000001);
                    assertEquals(sprite.getV((flipU ? 4 : 12) / 16.0F),
                            Float.intBitsToFloat(reflected.getVertices()[5]), .000001);
                    assertEquals(mirror.face(face), reflected.direction());
                    assertArrayEquals(data, mirror.reflect(reflected).getVertices());
                }
            }
        }
    }

    @Test
    void reflectedSideReversesDepthButCentredKeystoneReversesWidth() {
        var northSide = ArchHorizontalReflection.forState(Direction.NORTH, false);
        var northCentre = ArchHorizontalReflection.forState(Direction.NORTH, true);
        assertEquals(Direction.NORTH, northSide.face(Direction.SOUTH));
        assertEquals(Direction.EAST, northSide.face(Direction.EAST));
        assertEquals(Direction.WEST, northCentre.face(Direction.EAST));
        assertEquals(Direction.NORTH, northCentre.face(Direction.NORTH));

        var eastSide = ArchHorizontalReflection.forState(Direction.EAST, false);
        var eastCentre = ArchHorizontalReflection.forState(Direction.EAST, true);
        assertEquals(Direction.WEST, eastSide.face(Direction.EAST));
        assertEquals(Direction.SOUTH, eastCentre.face(Direction.NORTH));
    }

    @Test
    void twoMirrorsRestorePositionUvWindingAndNormals() {
        int[] data = new int[32];
        for (int vertex = 0; vertex < 4; vertex++) {
            int move = vertex * 8;
            data[move] = Float.floatToRawIntBits(0.125F + vertex * 0.125F);
            data[move + 1] = Float.floatToRawIntBits(0.25F + vertex * 0.125F);
            data[move + 2] = Float.floatToRawIntBits(0.25F + vertex * 0.125F);
            data[move + 4] = Float.floatToRawIntBits(vertex * 0.2F);
            data[move + 5] = Float.floatToRawIntBits(vertex * 0.3F);
            data[move + 7] = 0x007F0000; // south-facing unit normal
        }
        GeometryQuad original = new GeometryQuad(data, -1, Direction.SOUTH, null, true);
        var reflection = ArchHorizontalReflection.forState(Direction.NORTH, false);
        GeometryQuad once = reflection.reflect(original);
        GeometryQuad twice = reflection.reflect(once);

        assertEquals(Direction.NORTH, once.direction());
        assertEquals(Direction.SOUTH, twice.direction());
        assertEquals(Float.floatToRawIntBits(0.75F), once.getVertices()[2]);
        assertEquals(data[3 * 8 + 4], once.getVertices()[8 + 4]);
        assertArrayEquals(data, twice.getVertices());
    }
}
