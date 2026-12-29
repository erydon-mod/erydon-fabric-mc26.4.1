package com.oliver.erydon.mixin.client;

import net.minecraft.client.color.item.ItemTintSource;
import net.minecraft.client.renderer.item.CuboidItemModelWrapper;
import net.minecraft.client.renderer.item.ModelRenderProperties;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.client.resources.model.geometry.QuadCollection;
import org.joml.Matrix4fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.List;

/** Keep vanilla's display transforms, tints and render layers when supplying procedural geometry. */
@Mixin(CuboidItemModelWrapper.class)
public interface CuboidItemModelAccessor {
    @Accessor("itemQuads") ItemQuads erydon$quads();
    @Accessor("tints") List<ItemTintSource> erydon$tints();
    @Accessor("properties") ModelRenderProperties erydon$properties();
    @Accessor("transformation") Matrix4fc erydon$transformation();

    @Invoker("<init>")
    static CuboidItemModelWrapper erydon$create(List<ItemTintSource> tints, QuadCollection quads,
                                               ModelRenderProperties properties, Matrix4fc transformation) {
        throw new AssertionError();
    }
}
