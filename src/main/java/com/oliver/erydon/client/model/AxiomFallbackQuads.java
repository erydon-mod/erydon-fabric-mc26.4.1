package com.oliver.erydon.client.model;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.client.renderer.block.dispatch.BlockModelRotation;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import org.joml.Matrix4f;
import com.mojang.math.OctahedralGroup;
import com.mojang.math.Quadrant;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

final class AxiomFallbackQuads {
    private AxiomFallbackQuads() {
    }

    static List<GeometryQuad> collect(ErydonModel model, Direction requestedFace, RandomSource getRandom) {
        return collect(model, 0, requestedFace, getRandom);
    }

    static List<GeometryQuad> collectColumn(ErydonModel model, int degrees, Direction requestedFace, RandomSource getRandom) {
        if (degrees == 0) return collect(model, requestedFace, getRandom);
        if (degrees != 45) throw new IllegalArgumentException("Unexpected column orientation: " + degrees);
        // Rotated geometry may overhang the block and must never be neighbour-culled.
        // Return it once in the unculled bucket, matching the Fabric render path.
        if (requestedFace != null) return List.of();
        List<GeometryQuad> result = new ArrayList<>();
        for (GeometryQuad quad : collect(model, null, getRandom)) {
            result.add(rotateColumnDiagonal(quad));
        }
        return result;
    }

    static GeometryQuad rotateColumnDiagonal(GeometryQuad quad) {
        int[] data = quad.getVertices().clone();
        for (int vertex = 0; vertex < 4; vertex++) {
            int move = vertex * 8;
            float x = Float.intBitsToFloat(data[move]) - 0.5F;
            float z = Float.intBitsToFloat(data[move + 2]) - 0.5F;
            data[move] = Float.floatToRawIntBits(0.5F + WorldAlignedYRotation.diagonalX(x, z));
            data[move + 2] = Float.floatToRawIntBits(0.5F + WorldAlignedYRotation.diagonalZ(x, z));
            int normal = data[move + 7];
            float nx = (byte) normal / 127.0F;
            float nz = (byte) (normal >> 16) / 127.0F;
            int rx = Math.round(WorldAlignedYRotation.diagonalX(nx, nz) * 127.0F) & 255;
            int rz = Math.round(WorldAlignedYRotation.diagonalZ(nx, nz) * 127.0F) & 255;
            data[move + 7] = (normal & 0xFF00FF00) | rx | (rz << 16);
        }
        Direction source = quad.direction();
        Direction face = source == null ? null : Direction.getApproximateNearest(
                WorldAlignedYRotation.diagonalX(source.getStepX(), source.getStepZ()),
                source.getStepY(),
                WorldAlignedYRotation.diagonalZ(source.getStepX(), source.getStepZ()));
        return HorizontalUvLock.projectFlatHorizontal(new GeometryQuad(
                data, quad.getTintIndex(), face, quad.getSprite(), quad.isShade()));
    }

    static List<GeometryQuad> collect(ErydonModel model, int degrees, Direction requestedFace, RandomSource getRandom) {
        return collect(model, 0, degrees, requestedFace, getRandom);
    }

    static List<GeometryQuad> collect(ErydonModel model, int xDegrees, int yDegrees, Direction requestedFace, RandomSource getRandom) {
        if (model == null) {
            return List.of();
        }

        List<GeometryQuad> quads = new ArrayList<>();
        add(quads, model, xDegrees, yDegrees, requestedFace, getRandom);
        return quads;
    }

    static void add(List<GeometryQuad> quads, ErydonModel model, int degrees, Direction requestedFace, RandomSource getRandom) {
        add(quads, model, 0, degrees, requestedFace, getRandom, false);
    }

    static void add(List<GeometryQuad> quads,
                    ErydonModel model,
                    int degrees,
                    Direction requestedFace,
                    RandomSource getRandom,
                    boolean lockHorizontalUv) {
        add(quads, model, 0, degrees, requestedFace, getRandom, lockHorizontalUv);
    }

    static void add(List<GeometryQuad> quads, ErydonModel model, int xDegrees, int yDegrees, Direction requestedFace, RandomSource getRandom) {
        add(quads, model, xDegrees, yDegrees, requestedFace, getRandom, false);
    }

    private static void add(List<GeometryQuad> quads,
                            ErydonModel model,
                            int xDegrees,
                            int yDegrees,
                            Direction requestedFace,
                            RandomSource getRandom,
                            boolean lockHorizontalUv) {
        add(quads, model, xDegrees, yDegrees, requestedFace, getRandom, lockHorizontalUv, null);
    }

    static void addWithState(List<GeometryQuad> quads, ErydonModel model, BlockState state,
                             int degrees, Direction requestedFace, RandomSource getRandom, boolean lockHorizontalUv) {
        add(quads, model, 0, degrees, requestedFace, getRandom, lockHorizontalUv, state);
    }

    private static void add(List<GeometryQuad> quads, ErydonModel model, int xDegrees, int yDegrees,
                             Direction requestedFace, RandomSource getRandom, boolean lockHorizontalUv, BlockState state) {
        if (model == null) {
            return;
        }

        OctahedralGroup rotation = Quadrant.fromXYAngles(Quadrant.parseJson(Math.floorMod(xDegrees, 360)), Quadrant.parseJson(Math.floorMod(yDegrees, 360)));
        int yTurns = Math.floorMod(yDegrees / 90, 4);
        if (requestedFace == null) {
            addSourceQuads(quads, model, null, rotation, yTurns, lockHorizontalUv, getRandom, state);
            for (Direction face : Direction.values()) {
                addSourceQuads(quads, model, face, rotation, yTurns, lockHorizontalUv, getRandom, state);
            }
            return;
        }

        addSourceQuads(quads, model, inverseMapFace(requestedFace, rotation), rotation,
                yTurns, lockHorizontalUv, getRandom, state);
    }

    static List<GeometryQuad> filterByFace(List<GeometryQuad> quads, Direction requestedFace) {
        if (requestedFace == null) {
            return quads;
        }

        List<GeometryQuad> filtered = new ArrayList<>();
        for (GeometryQuad quad : quads) {
            if (quad.direction() == requestedFace) {
                filtered.add(quad);
            }
        }
        return filtered;
    }

    private static void addSourceQuads(List<GeometryQuad> quads,
                                       ErydonModel model,
                                       Direction sourceFace,
                                       OctahedralGroup rotation,
                                       int yTurns,
                                       boolean lockHorizontalUv,
                                       RandomSource getRandom,
                                       BlockState state) {
        for (GeometryQuad quad : model.getQuads(state, sourceFace, getRandom)) {
            GeometryQuad transformed = rotation == OctahedralGroup.IDENTITY
                    ? quad
                    : rotate(quad, rotation, yTurns, lockHorizontalUv);
            if (quads instanceof ArchQuadSources.Sources sources) {
                sources.add(transformed, sourceFace == null ? null
                        : rotation.rotate(sourceFace));
            } else {
                quads.add(transformed);
            }
        }
    }

    private static GeometryQuad rotate(GeometryQuad quad,
                                    OctahedralGroup rotation,
                                    int yTurns,
                                    boolean lockHorizontalUv) {
        int[] data = quad.getVertices().clone();
        Matrix4f matrix = BlockModelRotation.get(rotation).transformation().getMatrixCopy();
        for (int vertex = 0; vertex < 4; vertex++) {
            int move = vertex * 8;
            Vector3f position = new Vector3f(
                    Float.intBitsToFloat(data[move]) - 0.5F,
                    Float.intBitsToFloat(data[move + 1]) - 0.5F,
                    Float.intBitsToFloat(data[move + 2]) - 0.5F);
            matrix.transformPosition(position);
            data[move] = Float.floatToRawIntBits(position.x + 0.5F);
            data[move + 1] = Float.floatToRawIntBits(position.y + 0.5F);
            data[move + 2] = Float.floatToRawIntBits(position.z + 0.5F);
        }

        if (lockHorizontalUv && quad.direction() != null && quad.direction().getAxis() == Direction.Axis.Y) {
            HorizontalUvLock.apply(data, quad.getSprite(), quad.direction(), yTurns);
        }

        Direction face = quad.direction() == null ? null : rotation.rotate(quad.direction());
        return new GeometryQuad(data, quad.getTintIndex(), face, quad.getSprite(), quad.isShade());
    }

    private static Direction inverseMapFace(Direction face, OctahedralGroup rotation) {
        if (face == null) {
            return face;
        }

        for (Direction candidate : Direction.values()) {
            if (rotation.rotate(candidate) == face) {
                return candidate;
            }
        }
        return face;
    }
}
