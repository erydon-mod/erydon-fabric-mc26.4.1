package com.oliver.erydon.client.pom;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.tree.MethodInsnNode;

import static org.junit.jupiter.api.Assertions.*;

class ColumnMeshNormalFormatTest {
    @Test void currentIrisEncoderUsesItsOwnNormalAndTangentLayout() throws Exception {
        var encoder = InlaySubstrateVertexFormat.read(InlaySubstrateVertexFormat.ENCODER);
        var methods = new java.util.HashSet<String>();
        for (var method : encoder.methods) for (var instruction : method.instructions) {
            if (instruction instanceof MethodInsnNode call && call.owner.endsWith("/NormalHelper")) {
                methods.add(call.name);
            }
        }
        assertTrue(methods.contains("encodeNormalTangent"), methods.toString());
        assertFalse(methods.contains("octahedronEncode"));
        assertFalse(ColumnMeshNormalFormat.matchesEncoder(encoder));
        assertFalse(ColumnMeshNormalFormat.matchesTangentEncoder(encoder));
        assertFalse(ColumnMeshNormalFormat.supported());
        assertFalse(ColumnMeshNormalFormat.supportsTangents());
    }
}
