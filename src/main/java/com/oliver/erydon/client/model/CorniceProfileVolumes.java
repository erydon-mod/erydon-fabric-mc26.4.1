package com.oliver.erydon.client.model;

import net.minecraft.client.resources.model.cuboid.CuboidFace;
import net.minecraft.client.resources.model.cuboid.CuboidModelElement;
import net.minecraft.client.renderer.block.dispatch.BlockModelRotation;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.resources.Identifier;
import net.minecraft.core.Direction;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/** Bake-only closed authored element volumes used exclusively to close a new cut end. */
final class CorniceProfileVolumes {
    private CorniceProfileVolumes() { }

    static List<GeometryQuad> bake(ArchitecturalModel source, Function<Material, TextureAtlasSprite> textures, Identifier id) {
        ArchitecturalModel factory=source;
        List<GeometryQuad> result=new ArrayList<>();
        for(var element:source.getElements()) {
            if(element.faces().isEmpty())continue;
            CuboidFace material=element.faces().values().iterator().next();
            for(Direction direction:Direction.values()) {
                CuboidFace face=element.faces().get(direction);
                if(face==null)face=new CuboidFace(null,material.tintIndex(),material.texture(),
                        new CuboidFace.UVs(0,0,16,16), com.mojang.math.Quadrant.R0);
                result.add(factory.bake(element.from(),element.to(),face,textures.apply(source.resolveSprite(face.texture())),
                        direction,BlockModelRotation.IDENTITY,element.rotation(),element.shadeDirectionOverride()));
            }
        }
        return List.copyOf(result);
    }
}
