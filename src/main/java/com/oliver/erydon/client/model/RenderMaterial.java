package com.oliver.erydon.client.model;

import net.fabricmc.fabric.api.client.renderer.v1.mesh.MutableQuadView;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadView;
import net.fabricmc.fabric.api.util.TriState;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;

/** Layer and lighting attributes carried across generated or split terrain quads. */
record RenderMaterial(ChunkSectionLayer layer, TriState ambientOcclusion, boolean emissive) {
    static RenderMaterial read(QuadView quad) {
        return new RenderMaterial(quad.chunkLayer(), quad.ambientOcclusion(), quad.emissive());
    }

    <Q extends MutableQuadView> Q apply(Q quad) {
        if (layer != null) quad.chunkLayer(layer);
        quad.ambientOcclusion(ambientOcclusion).emissive(emissive);
        return quad;
    }
}

final class MaterialFinder {
    private ChunkSectionLayer layer;
    private TriState ao = TriState.DEFAULT;
    MaterialFinder clear() { layer = null; ao = TriState.DEFAULT; return this; }
    MaterialFinder blendMode(ChunkSectionLayer value) { layer = value; return this; }
    MaterialFinder ambientOcclusion(TriState value) { ao = value; return this; }
    RenderMaterial find() { return new RenderMaterial(layer, ao, false); }
}
