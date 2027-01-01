package com.oliver.erydon.client.model;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

public final class ArchLayerGeometryLaunchChecks {
    private ArchLayerGeometryLaunchChecks() {}

    /** Run under verifyWideArches after Minecraft has bootstrapped Block. */
    public static void verifyDepthProjection() {
        // Adjacent columns and rows straddle the 6x6 repeat at signed world coordinates.
        var cell = new SynapheiaCellGeometry.Cell(0, 0);
        for (Direction front : Direction.Plane.HORIZONTAL) for (int layers = 1; layers <= 8; layers++) {
            boolean depthX = front.getAxis() == Direction.Axis.X;
            for (Direction face : Direction.values()) {
                var fitted = ArchLayerBakedModel.fit(surface(face), front, layers, false);
                if (fitted.direction() != face) throw new AssertionError("Arch layer changed face " + face);
                int[] data = fitted.getVertices();
                for (int offset = 0; offset < 32; offset += 8) {
                    float x = Float.intBitsToFloat(data[offset]);
                    float y = Float.intBitsToFloat(data[offset + 1]);
                    float z = Float.intBitsToFloat(data[offset + 2]);
                    if (face == front) {
                        float depth = depthX ? x : z;
                        float expected = front.getAxisDirection() == Direction.AxisDirection.POSITIVE
                                ? layers / 8f : 1 - layers / 8f;
                        if (depth != expected) throw new AssertionError("Arch layer front at wrong depth");
                    }
                    var vertex = new SpiralStairCtmGeometry.Vertex(x, y, z, -1, 0, false, 0, 0, 0);
                    for (int column = 0; column <= 1; column++) for (int row = 0; row <= 1; row++) {
                        var pos = new BlockPos(-1, 5, -7).relative(depthX ? Direction.SOUTH : Direction.EAST, column).above(row);
                        float wx = pos.getX() + x, wy = pos.getY() + y, wz = pos.getZ() + z;
                        int tile = SynapheiaRepeatSelection.GRID.tileIndex(pos.getX(), pos.getY(), pos.getZ(), face);
                        float u = tile % 6 + SynapheiaCellGeometry.u(face, vertex, cell);
                        float v = tile / 6 + SynapheiaCellGeometry.v(face, vertex, cell);
                        float worldU = switch (face) {
                            case NORTH -> -wx;
                            case EAST -> -wz;
                            case WEST -> wz;
                            default -> wx;
                        };
                        float worldV = switch (face) {
                            case UP -> wz;
                            case DOWN -> -wz;
                            default -> 1 - wy;
                        };
                        // Eighths and integer coordinates are exact in binary.
                        if ((u - worldU) % 6 != 0 || (v - worldV) % 6 != 0) {
                            throw new AssertionError("Arch layer phase changed at " + pos + " " + front
                                    + " depth " + layers + "/8 on " + face);
                        }
                    }
                }
            }
        }
    }

    private static GeometryQuad surface(Direction face) {
        int[] data = new int[32];
        for (int i = 0; i < 4; i++) {
            int u = (i == 1 || i == 2) ? 1 : 0;
            // The (u, v) axes below wind toward west, down and south. Reverse
            // the first coordinate on the opposite faces, as vanilla cube quads do.
            if (face == Direction.EAST || face == Direction.UP || face == Direction.NORTH) u = 1 - u;
            int v = i >= 2 ? 1 : 0;
            int edge = face.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1 : 0;
            int x = face.getAxis() == Direction.Axis.X ? edge : u;
            int y = face.getAxis() == Direction.Axis.Y ? edge : v;
            int z = face.getAxis() == Direction.Axis.Z ? edge : face.getAxis() == Direction.Axis.X ? u : v;
            data[i * 8] = Float.floatToIntBits(x);
            data[i * 8 + 1] = Float.floatToIntBits(y);
            data[i * 8 + 2] = Float.floatToIntBits(z);
        }
        return new GeometryQuad(data, -1, face, null, true);
    }
}
