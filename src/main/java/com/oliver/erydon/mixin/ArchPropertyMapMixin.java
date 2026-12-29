package com.oliver.erydon.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.oliver.erydon.state.ArchPropertyMaps;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.Property;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Share the immutable array of property values, keeping each owner's vanilla neighbor arrays. */
@Mixin(StateDefinition.class)
public abstract class ArchPropertyMapMixin {
    @ModifyArg(method = "createMultiPropertyStates", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/StateDefinition$Factory;create(Ljava/lang/Object;[Lnet/minecraft/world/level/block/state/properties/Property;[Ljava/lang/Comparable;)Ljava/lang/Object;"),
            index = 2, require = 0)
    private static Comparable<?>[] erydon$shareArchProperties(Comparable<?>[] values,
            @Local(argsOnly = true) Object owner, @Local Property<?>[] keys) {
        return ArchPropertyMaps.share(owner, keys, values);
    }
}
