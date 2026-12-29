package com.oliver.erydon.client.model;

import net.fabricmc.fabric.api.client.renderer.v1.mesh.MutableQuadView;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.Identifier;
import net.minecraft.core.Direction;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.model.geom.builders.UVPair;

/** Keeps a horizontal face's texture aligned to world X/Z after a Y rotation. */
public final class HorizontalUvLock {
    private static final float SPRITE_UNITS = 16.0F;
    private static final float POSITION_EPSILON = 0.00001F;
    private static final float UV_BOUNDARY_EPSILON = 0.001F;

    private HorizontalUvLock() {
    }

    static void apply(MutableQuadView quad, TextureAtlasSprite sprite, Direction sourceFace, int turns) {
        int normalizedTurns = Math.floorMod(turns, 4);
        if (!isHorizontal(sourceFace) || normalizedTurns == 0 || !shouldLockSprite(sprite)) {
            return;
        }
        for (int vertex = 0; vertex < 4; vertex++) {
            float u = ModelParts.localU(sprite, quad.u(vertex)) * 16.0F;
            float v = ModelParts.localV(sprite, quad.v(vertex)) * 16.0F;
            quad.uv(vertex,
                    sprite.getU((lockedUNormalized(sourceFace, normalizedTurns, u, v)) / 16.0F),
                    sprite.getV((lockedVNormalized(sourceFace, normalizedTurns, u, v)) / 16.0F));
        }
    }

    static void apply(int[] vertexData, TextureAtlasSprite sprite, Direction sourceFace, int turns) {
        int normalizedTurns = Math.floorMod(turns, 4);
        if (!isHorizontal(sourceFace) || normalizedTurns == 0 || !shouldLockSprite(sprite)) {
            return;
        }
        for (int vertex = 0; vertex < 4; vertex++) {
            int move = vertex * 8;
            float u = ModelParts.localU(sprite, Float.intBitsToFloat(vertexData[move + 4])) * 16.0F;
            float v = ModelParts.localV(sprite, Float.intBitsToFloat(vertexData[move + 5])) * 16.0F;
            vertexData[move + 4] = Float.floatToRawIntBits(
                    sprite.getU((lockedUNormalized(sourceFace, normalizedTurns, u, v)) / 16.0F));
            vertexData[move + 5] = Float.floatToRawIntBits(
                    sprite.getV((lockedVNormalized(sourceFace, normalizedTurns, u, v)) / 16.0F));
        }
    }

    /**
     * Projects a geometrically flat horizontal quad onto world X/Z before CTM
     * wraps it. This is the missing equivalent of uvlock for element-level Y
     * rotations, including the 22.5 and 45 degree details used by Georgian walls.
     */
    public static GeometryQuad projectFlatHorizontal(GeometryQuad quad) {
        if (!isHorizontal(quad.direction()) || !shouldLockSprite(quad.getSprite())) return quad;
        return quad.withProjectedUVs(projectBakedHorizontal(quad.baked()));
    }

    /** Runtime equivalent for the optional diagonal column components. */
    static void projectFlatHorizontal(MutableQuadView quad, TextureAtlasSprite sprite, Direction face) {
        if (!isHorizontal(face) || !shouldLockSprite(sprite)) return;
        float[] u = new float[4];
        float[] v = new float[4];
        for (int vertex = 0; vertex < 4; vertex++) {
            if (Math.abs(quad.y(vertex) - quad.y(0)) > POSITION_EPSILON) return;
            u[vertex] = projectedU(face, quad.x(vertex), quad.z(vertex));
            v[vertex] = projectedV(face, quad.x(vertex), quad.z(vertex));
        }
        // Keep authored UVs on boundary-crossing faces; never wrap or shift them.
        if (!fitIntoSprite(u) || !fitIntoSprite(v)) return;
        shrinkTowardCentre(u, ModelParts.shrink(sprite));
        shrinkTowardCentre(v, ModelParts.shrink(sprite));
        for (int vertex = 0; vertex < 4; vertex++) {
            quad.uv(vertex, sprite.getU((u[vertex]) / 16.0F), sprite.getV((v[vertex]) / 16.0F));
        }
    }

    public static BakedQuad projectBakedHorizontal(BakedQuad quad) {
        Direction face = quad.direction();
        TextureAtlasSprite sprite = quad.materialInfo().sprite();
        if (!isHorizontal(face) || !shouldLockSprite(sprite)) return quad;
        float y = quad.position0().y();
        for (int i = 1; i < 4; i++) {
            if (Math.abs(quad.position(i).y() - y) > POSITION_EPSILON) return quad;
        }
        float[] u = new float[4];
        float[] v = new float[4];
        for (int i = 0; i < 4; i++) {
            var pos = quad.position(i);
            u[i] = projectedU(face, pos.x(), pos.z());
            v[i] = projectedV(face, pos.x(), pos.z());
        }
        if (!fitIntoSprite(u) || !fitIntoSprite(v)) return quad;
        float shrink = ModelParts.shrink(sprite);
        shrinkTowardCentre(u, shrink);
        shrinkTowardCentre(v, shrink);
        return new BakedQuad(quad.position0(), quad.position1(), quad.position2(), quad.position3(),
                packedUv(sprite, u[0], v[0]), packedUv(sprite, u[1], v[1]),
                packedUv(sprite, u[2], v[2]), packedUv(sprite, u[3], v[3]), face, quad.materialInfo());
    }

    private static long packedUv(TextureAtlasSprite sprite, float u, float v) {
        return UVPair.pack(sprite.getU(u / SPRITE_UNITS), sprite.getV(v / SPRITE_UNITS));
    }

    public static boolean shouldProjectAtBake(Identifier modelId) {
        if (modelId == null || !"erydon".equals(modelId.getNamespace())) {
            return false;
        }
        String path = modelId.getPath();
        if (path.endsWith("_icon") || path.endsWith("_item") || path.endsWith("_item_icon")) {
            return false;
        }
        if (path.startsWith("block/surround/")
                || path.startsWith("block/cornice/")
                || path.startsWith("block/arch/modern/")
                || path.startsWith("block/arch/romanesque/")
                || path.startsWith("block/arch/gothic/")
                || path.startsWith("block/arch/georgian/")
                || path.startsWith("block/column/circular/")
                || path.startsWith("block/column/square/")
                || path.startsWith("block/stairs/spiral/")
                || path.startsWith("block/window/arch/")
                || path.startsWith("block/window/gothic/")
                || path.startsWith("block/window/french_georgian/")) {
            return true;
        }
        return path.startsWith("block/wall/georgian/")
                && (path.endsWith("_post")
                || path.endsWith("_side")
                || path.endsWith("_pier")
                || path.endsWith("_pier_stub"));
    }

    /** Leaves cropped/directional non-material sprites such as glazing and lead untouched. */
    static boolean shouldLockTexture(Identifier textureId) {
        if (textureId == null || !"erydon".equals(textureId.getNamespace())) {
            return false;
        }
        String path = textureId.getPath();
        return path.startsWith("block/") && (path.endsWith("_block") || path.endsWith("_block_aged"));
    }

    private static boolean shouldLockSprite(TextureAtlasSprite sprite) {
        return sprite != null && shouldLockTexture(sprite.contents().name());
    }

    static float projectedU(Direction face, float x, float z) {
        return isHorizontal(face) ? x * SPRITE_UNITS : 0.0F;
    }

    static float projectedV(Direction face, float x, float z) {
        if (face == Direction.UP) {
            return z * SPRITE_UNITS;
        }
        if (face == Direction.DOWN) {
            return (1.0F - z) * SPRITE_UNITS;
        }
        return 0.0F;
    }

    static boolean fitIntoSprite(float[] values) {
        for (int i = 0; i < values.length; i++) {
            float value = values[i];
            if (!Float.isFinite(value)) {
                return false;
            }
            if (value < -UV_BOUNDARY_EPSILON || value > SPRITE_UNITS + UV_BOUNDARY_EPSILON) {
                return false;
            }
            values[i] = Math.max(0.0F, Math.min(SPRITE_UNITS, value));
        }
        return true;
    }

    private static void shrinkTowardCentre(float[] values, float delta) {
        float centre = 0.0F;
        for (float value : values) {
            centre += value;
        }
        centre /= values.length;
        for (int i = 0; i < values.length; i++) {
            values[i] += delta * (centre - values[i]);
        }
    }

    static float lockedU(Direction sourceFace, int turns, float u, float v) {
        return lockedUNormalized(sourceFace, Math.floorMod(turns, 4), u, v);
    }

    private static float lockedUNormalized(Direction sourceFace, int normalizedTurns, float u, float v) {
        if (sourceFace == Direction.UP) {
            return switch (normalizedTurns) {
                case 1 -> SPRITE_UNITS - v;
                case 2 -> SPRITE_UNITS - u;
                case 3 -> v;
                default -> u;
            };
        }
        if (sourceFace == Direction.DOWN) {
            return switch (normalizedTurns) {
                case 1 -> v;
                case 2 -> SPRITE_UNITS - u;
                case 3 -> SPRITE_UNITS - v;
                default -> u;
            };
        }
        return u;
    }

    static float lockedV(Direction sourceFace, int turns, float u, float v) {
        return lockedVNormalized(sourceFace, Math.floorMod(turns, 4), u, v);
    }

    private static float lockedVNormalized(Direction sourceFace, int normalizedTurns, float u, float v) {
        if (sourceFace == Direction.UP) {
            return switch (normalizedTurns) {
                case 1 -> u;
                case 2 -> SPRITE_UNITS - v;
                case 3 -> SPRITE_UNITS - u;
                default -> v;
            };
        }
        if (sourceFace == Direction.DOWN) {
            return switch (normalizedTurns) {
                case 1 -> SPRITE_UNITS - u;
                case 2 -> SPRITE_UNITS - v;
                case 3 -> u;
                default -> v;
            };
        }
        return v;
    }

    private static boolean isHorizontal(Direction face) {
        return face != null && face.getAxis() == Direction.Axis.Y;
    }
}
