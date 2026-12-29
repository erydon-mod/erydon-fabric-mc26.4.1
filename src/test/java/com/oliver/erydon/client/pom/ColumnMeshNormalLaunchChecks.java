package com.oliver.erydon.client.pom;

/** Validate the native 26.4 terrain path at Fabric pre-launch without touching GPU memory. */
public final class ColumnMeshNormalLaunchChecks {
    private ColumnMeshNormalLaunchChecks() { }

    public static void run() throws Exception {
        Class<?> encoder = Class.forName(InlaySubstrateVertexFormat.ENCODER.replace('/', '.'), false,
                ColumnMeshNormalLaunchChecks.class.getClassLoader());
        if (InlaySubstrateTransport.rendererSupported() || InlaySubstrateVertexFormat.supported()
                || ColumnMeshNormalFormat.supported() || ColumnMeshNormalFormat.supportsTangents()) {
            throw new AssertionError("Old terrain write layout must be rejected on Iris 1.12");
        }
        for (var method : encoder.getDeclaredMethods()) {
            if (method.getName().contains("writeInlaySubstrate")) {
                throw new AssertionError("Legacy terrain write hook woven into the 26.4 encoder");
            }
        }
    }
}
