package com.oliver.erydon.client.pom;

import net.irisshaders.iris.vertices.NormI8;
import net.irisshaders.iris.vertices.NormalHelper;
import org.joml.Vector3f;

/** Iris 1.12 stores a 24-bit octahedral normal and an 8-bit diamond tangent. */
public final class IrisTerrainFixture {
    private IrisTerrainFixture() {}

    public static int normal(float x, float y, float z) {
        return NormalHelper.encodeNormal(x, y, z);
    }

    public static int tangent(int normal, int tangent) {
        return NormalHelper.encodeNormalTangent(unpack(normal), unpack(tangent),
                new Vector3f(), new Vector3f(), new Vector3f()) & 0xff000000;
    }

    public static int project(net.minecraft.core.Direction face, int normal) {
        return ColumnMeshTangentFrame.pack(face, normal);
    }

    private static Vector3f unpack(int vector) {
        return new Vector3f(NormI8.unpackX(vector), NormI8.unpackY(vector), NormI8.unpackZ(vector));
    }
}
