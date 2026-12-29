package com.oliver.erydon.client.model;

import net.minecraft.client.renderer.block.dispatch.ModelState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ResolvedModel;
import net.minecraft.client.resources.model.cuboid.*;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import org.joml.Vector3fc;
import java.util.List;

/** View of the resolved cuboid geometry, retaining the child's material bindings. */
record ArchitecturalModel(ModelBaker baker, ResolvedModel resolved, UnbakedCuboidGeometry geometry) {
    static ArchitecturalModel resolve(ModelBaker baker, Identifier id) {
        var model = baker.getModel(id);
        return model.getTopGeometry() instanceof UnbakedCuboidGeometry geometry
                ? new ArchitecturalModel(baker, model, geometry) : null;
    }

    List<CuboidModelElement> getElements() { return geometry.elements(); }
    List<Identifier> getModelDependencies() {
        var parent = resolved.wrapped().parent();
        return parent == null ? List.of() : List.of(parent);
    }
    Material resolveSprite(String key) { return resolved.getTopTextureSlots().getMaterial(key); }
    TextureAtlasSprite sprite(Material material) { return baker.materials().get(material, resolved).sprite(); }

    GeometryQuad bake(Vector3fc from, Vector3fc to, CuboidFace face, TextureAtlasSprite sprite,
                      Direction side, ModelState state, CuboidRotation rotation, Direction shade) {
        return new GeometryQuad(FaceBakery.bakeQuad(baker, from, to, face,
                new Material.Baked(sprite, false), side, state, rotation, shade, 0));
    }
}
