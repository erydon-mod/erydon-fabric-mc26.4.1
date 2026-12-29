package com.oliver.erydon.mixin.client;

import com.mojang.blaze3d.platform.Transparency;
import com.oliver.erydon.Erydon;
import net.minecraft.client.resources.model.cuboid.CuboidFace;
import net.minecraft.client.resources.model.cuboid.FaceBakery;
import net.minecraft.client.resources.model.sprite.Material;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Some authored faces cross a tile boundary before projection or clipping. */
@Mixin(FaceBakery.class)
abstract class FaceTransparencyMixin {
    @Inject(method = "computeMaterialTransparency", at = @At("HEAD"), cancellable = true)
    private static void erydon$boundAlphaScan(Material.Baked material, CuboidFace.UVs uv,
                                              CallbackInfoReturnable<Transparency> result) {
        if (material.forceTranslucent()) return;
        // Flipped charts can have their two endpoints in either order.
        if (erydon$insideTile(uv.minU()) && erydon$insideTile(uv.minV())
                && erydon$insideTile(uv.maxU()) && erydon$insideTile(uv.maxV())) return;
        var sprite = material.sprite();
        if (Erydon.MOD_ID.equals(sprite.contents().name().getNamespace())) {
            // Use the precomputed full-sprite classification without changing texture coordinates.
            result.setReturnValue(sprite.transparency());
        }
    }

    private static boolean erydon$insideTile(float coordinate) {
        return coordinate >= 0 && coordinate <= 16;
    }
}
