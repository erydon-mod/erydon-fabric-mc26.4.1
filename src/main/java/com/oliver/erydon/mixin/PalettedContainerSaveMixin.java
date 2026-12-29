package com.oliver.erydon.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.level.chunk.Strategy;
import net.minecraft.util.Mth;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

// The injector must outrank Lithium 0.15's priority-1000 serialize overwrite.
@Mixin(value = PalettedContainer.class, priority = 1100)
public abstract class PalettedContainerSaveMixin {
    private static final boolean CAP_SAVE_PALETTE =
            Boolean.parseBoolean(System.getProperty("erydon.perf.save_palette_cap", "true"));

    // The temporary palette cannot contain more unique values than there are cells.
    // Preserve the actual global storage width for reading and serializing entries.
    @ModifyExpressionValue(method = "pack", require = 1, allow = 1,
            at = @At(value = "INVOKE", ordinal = 0, target = "Lnet/minecraft/util/BitStorage;getBits()I"))
    private int erydon$capTemporaryPaletteBits(int storageBits, Strategy<?> strategy) {
        return CAP_SAVE_PALETTE ? Math.min(storageBits, Mth.ceillog2(strategy.entryCount())) : storageBits;
    }
}
